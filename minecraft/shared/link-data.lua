#!/usr/bin/env lua5.4
-- Keep the persistent files in the data volume, symlinked into the server dir.
local stat = require("posix.sys.stat")
local unistd = require("posix.unistd")
local wait = require("posix.sys.wait")

io.stdout:setvbuf("line")

-- Required setting, from the image (build) or compose (env)
local function need(name)
    local value = os.getenv(name)
    if value == nil or value == "" then
        io.stderr:write("    Error: ", name, " is not set\n")
        os.exit(1)
    end
    return value
end

-- Run a command without a shell; abort when it fails
local function run(argv)
    io.stdout:flush()
    local pid = assert(unistd.fork())
    if pid == 0 then
        unistd.execp(argv[1], { table.unpack(argv, 2) })
        io.stderr:write("    Error: cannot run ", argv[1], "\n")
        unistd._exit(127)
    end
    local _, how, status = wait.wait(pid)
    if how ~= "exited" or status ~= 0 then
        io.stderr:write("    Error: ", table.concat(argv, " "), " failed\n")
        os.exit(1)
    end
end

local function dirname(path)
    local dir = path:match("^(.*)/[^/]*$")
    if dir == nil then
        return "."
    elseif dir == "" then
        return "/"
    end
    return dir
end

local function mkdir_p(path)
    local current = path:sub(1, 1) == "/" and "" or "."
    for part in path:gmatch("[^/]+") do
        current = current .. "/" .. part
        if stat.stat(current) == nil then
            local ok, err = stat.mkdir(current)
            if not ok and stat.stat(current) == nil then
                error(err)
            end
        end
    end
end

local SERVER_DIR = need("SERVER_DIR")
local DATA_DIR = need("DATA_DIR")
local PERSIST = need("PERSIST")

print("==> Linking persistent files")
print("    Server dir : " .. SERVER_DIR)
print("    Data dir   : " .. DATA_DIR)

for entry in PERSIST:gmatch("%S+") do
    local name = entry:gsub("/$", "")
    local src = SERVER_DIR .. "/" .. name
    local dst = DATA_DIR .. "/" .. name

    -- First run: seed the volume with what the image shipped.
    -- Afterwards the volume copy always wins over the image copy.
    local src_st = stat.lstat(src)
    if src_st and stat.S_ISLNK(src_st.st_mode) == 0 then
        if stat.stat(dst) then
            run({ "rm", "-rf", src })
        else
            mkdir_p(dirname(dst))
            -- mv, not os.rename: the volume is another filesystem
            run({ "mv", src, dst })
            print("    Seeded " .. name .. " from the image")
        end
    end

    if entry:sub(-1) == "/" then
        mkdir_p(dst)
    end

    -- Same as ln -sfn: replace the link if there is one
    mkdir_p(dirname(src))
    if stat.lstat(src) then
        assert(os.remove(src))
    end
    assert(unistd.link(dst, src, true))
    print("    " .. name .. " -> " .. dst)
end
