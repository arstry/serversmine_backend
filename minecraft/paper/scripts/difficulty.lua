#!/usr/bin/env lua
-- Change the difficulty of every Paper world: saved in args/world.properties
-- (applied on each start) and sent to the server's console when it is running.
-- Paper keeps world, world_nether and world_the_end as separate worlds, each
-- with its own difficulty, and /difficulty only changes the world it runs in,
-- so the Nether and the End get theirs through `execute in`.
-- Runs on the host, needs docker and script (util-linux).
-- Usage: difficulty.lua <peaceful|easy|normal|hard>
local CONTAINER = "paper"
local DIMENSIONS = { "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end" }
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

-- Running server: type the commands in its console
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
for _, dimension in ipairs(DIMENSIONS) do
    console:write("execute in ", dimension, " run difficulty ", level, "\r")
    console:flush()
end
os.execute("sleep 1")
-- Ctrl-p Ctrl-q: detach, leaving the server running
console:write("\16\17")
console:close()
print("Sent to " .. CONTAINER .. " for " .. table.concat(DIMENSIONS, ", ")
    .. "; check with: docker compose logs " .. CONTAINER)
