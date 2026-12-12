#!/usr/bin/env lua5.4
-- Install a Fabric server with the official Fabric installer, checking the Java
-- version Minecraft requires and the checksums of the installer and server.jar.
-- Usage: download-fabric.lua <minecraft version> <loader|latest> <installer|latest> <java version> <output dir>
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

local USAGE = "usage: download-fabric.lua <minecraft version> <loader> <installer> <java version> <output dir>"
for i = 1, 5 do
    if arg[i] == nil or arg[i] == "" then
        die(USAGE)
    end
end
local VERSION, LOADER, INSTALLER, OUT_DIR = arg[1], arg[2], arg[3], arg[5]
local JAVA_VERSION = tonumber(arg[4]) or die("java version must be a number")
local META = "https://meta.fabricmc.net/v2/versions"
local MOJANG = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

print("==> Installing Fabric")
print("    Version    : " .. VERSION)
print("    Output dir : " .. OUT_DIR)

-- Minecraft version: Java minimum and server.jar checksum come from Mojang
local manifest = fetch_json(MOJANG) or die("cannot read Mojang's version list")
local version_url
for _, version in ipairs(manifest.versions) do
    if version.id == VERSION then
        version_url = version.url
        break
    end
end
if version_url == nil then
    die("Minecraft has no version " .. VERSION)
end
local version_json = fetch_json(version_url) or die("cannot read Minecraft " .. VERSION)
local java_min = tonumber(version_json.javaVersion.majorVersion)
local server_sha1 = version_json.downloads.server.sha1
if JAVA_VERSION < java_min then
    die(("Minecraft %s requires Java %d+, image uses Java %d"):format(VERSION, java_min, JAVA_VERSION))
end

-- Loader: the newest stable one for this version, or the one asked for
local loaders = fetch_json(META .. "/loader/" .. VERSION)
if loaders == nil or #loaders == 0 then
    die("Fabric does not support Minecraft " .. VERSION)
end
if LOADER == "latest" then
    LOADER = loaders[1].loader.version
    for _, entry in ipairs(loaders) do
        if entry.loader.stable then
            LOADER = entry.loader.version
            break
        end
    end
end
local loader_stable
for _, entry in ipairs(loaders) do
    if entry.loader.version == LOADER then
        loader_stable = entry.loader.stable
        break
    end
end
if loader_stable == nil then
    die(("Fabric has no loader %s for Minecraft %s"):format(LOADER, VERSION))
end
print("    Loader     : " .. LOADER)
if not loader_stable then
    warn("loader " .. LOADER .. " is not a stable build")
end

-- Installer: the newest stable one, or the one asked for
local installers = fetch_json(META .. "/installer") or die("cannot read Fabric's installer list")
if INSTALLER == "latest" then
    for _, entry in ipairs(installers) do
        if entry.stable then
            INSTALLER = entry.version
            break
        end
    end
end
local installer_url
for _, entry in ipairs(installers) do
    if entry.version == INSTALLER then
        installer_url = entry.url
        break
    end
end
if installer_url == nil then
    die("Fabric has no installer " .. INSTALLER)
end
print("    Installer  : " .. INSTALLER)

local mktemp = assert(io.popen("mktemp -d"))
local work_dir = mktemp:read("l")
mktemp:close()
local installer = work_dir .. "/installer.jar"

if not sh("curl -fsSL -o " .. quote(installer) .. " " .. quote(installer_url)) then
    die("cannot download " .. installer_url)
end
local installer_sha256 = (fetch(installer_url .. ".sha256") or ""):match("%x+")
    or die("cannot read the installer's checksum")
verify("sha256sum", installer_sha256, installer)

if not sh("mkdir -p " .. quote(OUT_DIR)) then
    die("cannot create " .. OUT_DIR)
end
if not sh(("java -jar %s server -dir %s -mcversion %s -loader %s -downloadMinecraft"):format(
    quote(installer), quote(OUT_DIR), quote(VERSION), quote(LOADER))) then
    die("the Fabric installer failed")
end
sh("rm -rf " .. quote(work_dir))

-- The launcher starts server.jar; make sure it is Mojang's
verify("sha1sum", server_sha1, OUT_DIR .. "/server.jar")
