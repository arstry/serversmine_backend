#!/usr/bin/env lua5.4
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

-- Optional setting: nil when unset or empty
local function opt(name)
    local value = os.getenv(name)
    if value == "" then
        return nil
    end
    return value
end

local function die(...)
    local lines = { ... }
    io.stderr:write("    Error: ", lines[1], "\n")
    for i = 2, #lines do
        io.stderr:write("    ", lines[i], "\n")
    end
    os.exit(1)
end

-- Replace this process, so signals from docker stop reach the server
local function exec(argv)
    io.stdout:flush()
    local _, err = unistd.execp(argv[1], { table.unpack(argv, 2) })
    die("cannot run " .. argv[1] .. ": " .. tostring(err))
end

-- Run a command and wait for it; abort when it fails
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
        os.exit(how == "exited" and status or 1)
    end
end

local function is_type(path, check)
    local st = stat.stat(path)
    return st ~= nil and check(st.st_mode) ~= 0
end

local function append_words(list, text)
    for word in text:gmatch("%S+") do
        list[#list + 1] = word
    end
end

local SERVER_DIR = need("SERVER_DIR")

if unistd.geteuid() == 0 then
    exec({ "run-as-user.lua", arg[0], table.unpack(arg) })
end

run({ "link-data.lua" })
run({ "build-properties.lua" })

assert(unistd.chdir(SERVER_DIR))

print("==> Starting server")
local java = assert(io.popen("java -version 2>&1"))
print("    Java : " .. (java:read("l") or "unknown"))
java:close()

local start_cmd = opt("START_CMD")
if start_cmd then
    print("    Command : " .. start_cmd)
    exec({ "bash", "-c", "exec " .. start_cmd })
end

-- Forge starts from the installer's argument file (classpath, modules and
-- main class), the same way its run.sh does
local args_file = need("SERVER_ARGS_FILE")
if not is_type(args_file, stat.S_ISREG) then
    die(("%s not found in %s."):format(args_file, SERVER_DIR),
        "Set SERVER_ARGS_FILE or START_CMD to choose how to start the server.")
end

-- user_jvm_args.txt holds memory and flags;
-- JVM_OPTS adds to it, or replaces the fallback memory when it is missing
local jvm_opts = {}
if is_type("user_jvm_args.txt", stat.S_ISREG) then
    jvm_opts[1] = "@user_jvm_args.txt"
    append_words(jvm_opts, opt("JVM_OPTS") or "")
else
    append_words(jvm_opts, opt("JVM_OPTS") or need("DEFAULT_JVM_OPTS"))
end
print(("    Command : java %s @%s nogui"):format(table.concat(jvm_opts, " "), args_file))

local argv = { "java" }
table.move(jvm_opts, 1, #jvm_opts, #argv + 1, argv)
argv[#argv + 1] = "@" .. args_file
argv[#argv + 1] = "nogui"
exec(argv)
