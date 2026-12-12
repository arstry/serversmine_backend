#!/usr/bin/env lua5.4
-- Download a Paper server jar from the PaperMC API, checking the Java version
-- it requires and the jar's checksum.
-- Usage: download-paper.lua <minecraft version> <build|latest> <java version> <output dir>
local cjson = require("cjson")

io.stdout:setvbuf("line")

local function die(message)
    io.stderr:write("    Error: ", message, "\n")
    os.exit(1)
end

local function warn(message)
    io.stderr:write("    Warning: ", message, "\n")
end

-- Single-quote for the shell
local function quote(text)
    return "'" .. (text:gsub("'", "'\\''")) .. "'"
end

-- Run a shell command; true when it exits with 0
local function sh(command)
    return os.execute(command) == true
end

-- Response body, or nil when the request fails
local function fetch(url)
    local pipe = assert(io.popen("curl -fsSL " .. quote(url)))
    local body = pipe:read("a")
    if not pipe:close() then
        return nil
    end
    return body
end

local function fetch_json(url)
    local body = fetch(url)
    if body == nil then
        return nil
    end
    local ok, data = pcall(cjson.decode, body)
    if ok then
        return data
    end
    return nil
end

local function verify(tool, sum, file)
    if not sh("printf '%s\\n' " .. quote(sum .. "  " .. file) .. " | " .. tool .. " -c -") then
        die(file .. " does not match its " .. tool .. " checksum")
    end
end

local USAGE = "usage: download-paper.lua <version> <build> <java version> <output dir>"
for i = 1, 4 do
    if arg[i] == nil or arg[i] == "" then
        die(USAGE)
    end
end
local VERSION, BUILD, OUT_DIR = arg[1], arg[2], arg[4]
local JAVA_VERSION = tonumber(arg[3]) or die("java version must be a number")
local API = "https://fill.papermc.io/v3/projects/paper"

print("==> Downloading Paper")
print("    Version    : " .. VERSION)
print("    Build      : " .. BUILD)
print("    Output dir : " .. OUT_DIR)

local version_json = fetch_json(API .. "/versions/" .. VERSION) or die("Paper has no version " .. VERSION)

local java_min = tonumber(version_json.version.java.version.minimum)
if JAVA_VERSION < java_min then
    die(("Paper %s requires Java %d+, image uses Java %d"):format(VERSION, java_min, JAVA_VERSION))
end

local build_json = fetch_json(API .. "/versions/" .. VERSION .. "/builds/" .. BUILD)
    or die(("Paper %s has no build %s"):format(VERSION, BUILD))

local channel = build_json.channel
local download = build_json.downloads["server:default"]

print("    Jar        : " .. download.name .. " (" .. channel .. ")")
if channel ~= "STABLE" then
    warn("build " .. BUILD .. " is not a stable build")
end

local jar = OUT_DIR .. "/" .. download.name
if not sh("mkdir -p " .. quote(OUT_DIR)) then
    die("cannot create " .. OUT_DIR)
end
if not sh("curl -fsSL -o " .. quote(jar) .. " " .. quote(download.url)) then
    die("cannot download " .. download.url)
end
verify("sha256sum", download.checksums.sha256, jar)
