#!/usr/bin/env lua5.4
-- Build the server.properties the server reads by merging, in order of precedence:
-- the server's own server.properties < server.properties < world.properties (data volume)
local stat = require("posix.sys.stat")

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

local function is_regular(st)
    return st ~= nil and stat.S_ISREG(st.st_mode) ~= 0
end

local SERVER_DIR = need("SERVER_DIR")
local DATA_DIR = need("DATA_DIR")
local TARGET = SERVER_DIR .. "/server.properties"
local DEFAULTS = SERVER_DIR .. "/server.properties.defaults"

print("==> Building server.properties")

-- Keep the server's own copy aside once, so every start merges from the same base
if is_regular(stat.lstat(TARGET)) and stat.stat(DEFAULTS) == nil then
    assert(os.rename(TARGET, DEFAULTS))
end

local sources = {}
for _, file in ipairs({ DEFAULTS, DATA_DIR .. "/server.properties", DATA_DIR .. "/world.properties" }) do
    if is_regular(stat.stat(file)) then
        sources[#sources + 1] = file
        print("    + " .. file)
    end
end

if #sources == 0 then
    print("    No properties found, the server will generate its defaults")
    os.exit(0)
end

-- Later files override earlier ones; keys keep their first-seen order
local order, values = {}, {}
for _, file in ipairs(sources) do
    for line in io.lines(file) do
        if not line:match("^%s*[#!]") then
            local key, value = line:match("^([^=]*)=(.*)$")
            if key then
                if values[key] == nil then
                    order[#order + 1] = key
                end
                values[key] = value
            end
        end
    end
end

os.remove(TARGET)
local out = assert(io.open(TARGET, "w"))
out:write("# Generated on container start from: ", table.concat(sources, " "), "\n")
out:write("# Edit those files instead, changes here are lost on restart\n")
for _, key in ipairs(order) do
    out:write(key, "=", values[key], "\n")
end
out:close()

print("    Wrote " .. TARGET)
