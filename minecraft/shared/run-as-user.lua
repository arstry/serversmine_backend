#!/usr/bin/env lua5.4
-- Align the image's default user with PUID/PGID, so files written to the data
-- volume belong to the host user, then run the given command as that user.
-- Usage: run-as-user.lua <command> [args...]   (must run as root)
local grp = require("posix.grp")
local pwd = require("posix.pwd")
local stat = require("posix.sys.stat")
local stdlib = require("posix.stdlib")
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

local function die(message)
    io.stderr:write("    Error: ", message, "\n")
    os.exit(1)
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
        die(table.concat(argv, " ") .. " failed")
    end
end

if #arg == 0 then
    die("usage: run-as-user.lua <command> [args...]")
end

local SERVER_DIR = need("SERVER_DIR")
local RUN_USER = need("RUN_USER")

-- Read on every use: groupmod/usermod below change it
local function user()
    return pwd.getpwnam(RUN_USER) or die("user " .. RUN_USER .. " not found")
end

local PUID = tonumber(opt("PUID") or user().pw_uid) or die("PUID must be a number")
local PGID = tonumber(opt("PGID") or user().pw_gid) or die("PGID must be a number")

print("==> Preparing user")

if user().pw_gid ~= PGID then
    run({ "groupmod", "-o", "-g", tostring(PGID), grp.getgrgid(user().pw_gid).gr_name })
    print("    Group id changed to " .. PGID)
end

if user().pw_uid ~= PUID then
    run({ "usermod", "-o", "-u", tostring(PUID), RUN_USER })
    print("    User id changed to " .. PUID)
end

-- The server dir comes from the image owned by the default ids
local server_dir = assert(stat.stat(SERVER_DIR))
if server_dir.st_uid ~= PUID or server_dir.st_gid ~= PGID then
    run({ "chown", "-R", PUID .. ":" .. PGID, SERVER_DIR })
    print("    Server dir ownership updated")
end

print(("    Running as %s (%d:%d)"):format(RUN_USER, PUID, PGID))

stdlib.setenv("HOME", user().pw_dir)

local argv = { "--reuid=" .. RUN_USER, "--regid=" .. PGID, "--init-groups", "--" }
for i = 1, #arg do
    argv[#argv + 1] = arg[i]
end
io.stdout:flush()
local _, err = unistd.execp("setpriv", argv)
die("cannot run setpriv: " .. tostring(err))
