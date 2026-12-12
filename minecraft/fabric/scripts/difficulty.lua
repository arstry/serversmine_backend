#!/usr/bin/env lua
-- Change the server's difficulty: saved in args/world.properties (applied on
-- each start) and sent to the server's console when it is running.
-- Fabric keeps the vanilla rule: one difficulty for the whole server, so the
-- Nether and the End always follow the overworld.
-- Runs on the host, needs docker and script (util-linux).
-- Usage: difficulty.lua <peaceful|easy|normal|hard>
local CONTAINER = "fabric"
local LEVELS = { peaceful = true, easy = true, normal = true, hard = true }

local function die(message)
    io.stderr:write("Error: ", message, "\n")
    os.exit(1)
end

-- Single-quote for the shell
local function quote(text)
    return "'" .. (text:gsub("'", "'\\''")) .. "'"
end

local level = arg[1] or die("usage: difficulty.lua <peaceful|easy|normal|hard>")
if not LEVELS[level] then
    die("difficulty must be peaceful, easy, normal or hard, got " .. level)
end

-- args/ sits next to scripts/, one level up from this script
local script_dir = arg[0]:match("^(.*)/[^/]*$") or "."
local properties = script_dir .. "/../args/world.properties"

-- Replace difficulty= in world.properties, keeping every other line
local lines, found = {}, false
local input = io.open(properties, "r")
if input then
    for line in input:lines() do
        if line:match("^difficulty=") then
            line = "difficulty=" .. level
            found = true
        end
        lines[#lines + 1] = line
    end
    input:close()
end
if not found then
    lines[#lines + 1] = "difficulty=" .. level
end
local output = assert(io.open(properties, "w"))
output:write(table.concat(lines, "\n"), "\n")
output:close()
print("Saved difficulty=" .. level .. " in " .. properties)

-- Running server: type the command in its console
local inspect = assert(io.popen("docker inspect -f '{{.State.Running}}' " .. CONTAINER .. " 2>/dev/null"))
local running = inspect:read("l") == "true"
inspect:close()
if not running then
    print("Container " .. CONTAINER .. " is not running: the difficulty applies on its next start")
    os.exit(0)
end

-- docker attach only reads from a terminal: script gives it one
local console = assert(io.popen("script -qfc "
    .. quote("docker attach --detach-keys=ctrl-p,ctrl-q " .. CONTAINER)
    .. " /dev/null > /dev/null", "w"))
-- Wait for attach to put the terminal in raw mode before typing
os.execute("sleep 1")
console:write("difficulty ", level, "\r")
console:flush()
os.execute("sleep 1")
-- Ctrl-p Ctrl-q: detach, leaving the server running
console:write("\16\17")
console:close()
print("Sent to " .. CONTAINER .. "; check with: docker compose logs " .. CONTAINER)
