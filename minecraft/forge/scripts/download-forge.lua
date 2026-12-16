#!/usr/bin/env lua5.4
-- Install a Forge server with the official Forge installer, checking the Java
-- version Minecraft requires and the installer's checksum.
-- Usage: download-forge.lua <minecraft version> <forge version|recommended|latest> <java version> <output dir>
local cjson = require("cjson")

io.stdout:setvbuf("line")

local function die(message)
    io.stderr:write("    Error: ", message, "\n")
    os.exit(1)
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

local USAGE = "usage: download-forge.lua <minecraft version> <forge version|recommended|latest> <java version> <output dir>"
for i = 1, 4 do
    if arg[i] == nil or arg[i] == "" then
        die(USAGE)
    end
end
local VERSION, FORGE, OUT_DIR = arg[1], arg[2], arg[4]
local JAVA_VERSION = tonumber(arg[3]) or die("java version must be a number")
local MOJANG = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
local PROMOTIONS = "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json"
local MAVEN = "https://maven.minecraftforge.net/net/minecraftforge/forge"

print("==> Installing Forge")
print("    Version    : " .. VERSION)
print("    Output dir : " .. OUT_DIR)

-- Minecraft version: the Java minimum comes from Mojang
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
if JAVA_VERSION < java_min then
    die(("Minecraft %s requires Java %d+, image uses Java %d"):format(VERSION, java_min, JAVA_VERSION))
end

-- Forge: the promoted build for this version, or the one asked for
if FORGE == "recommended" or FORGE == "latest" then
    local promotions = fetch_json(PROMOTIONS) or die("cannot read Forge's promoted builds")
    FORGE = promotions.promos[VERSION .. "-" .. FORGE]
        or die(("Forge has no %s build for Minecraft %s"):format(arg[2], VERSION))
end
print("    Forge      : " .. FORGE)

local full = VERSION .. "-" .. FORGE
local installer_url = ("%s/%s/forge-%s-installer.jar"):format(MAVEN, full, full)

local mktemp = assert(io.popen("mktemp -d"))
local work_dir = mktemp:read("l")
mktemp:close()
local installer = work_dir .. "/installer.jar"

if not sh("curl -fsSL -o " .. quote(installer) .. " " .. quote(installer_url)) then
    die(("Forge has no build %s for Minecraft %s"):format(FORGE, VERSION))
end
local installer_sha256 = (fetch(installer_url .. ".sha256") or ""):match("%x+")
    or die("cannot read the installer's checksum")
if not sh("printf '%s\\n' " .. quote(installer_sha256 .. "  " .. installer) .. " | sha256sum -c -") then
    die("the installer does not match its sha256 checksum")
end

if not sh("mkdir -p " .. quote(OUT_DIR)) then
    die("cannot create " .. OUT_DIR)
end
-- The installer downloads Minecraft and the libraries and checks their hashes;
-- it writes its log to the working dir, so it runs from the temp dir
if not sh(("cd %s && java -jar %s --installServer %s"):format(
    quote(work_dir), quote(installer), quote(OUT_DIR))) then
    die("the Forge installer failed")
end
sh("rm -rf " .. quote(work_dir))

-- Forge 1.17+ starts from an argument file, not a jar; expose it under a
-- fixed name so the entrypoint does not depend on the version
local args_file = ("libraries/net/minecraftforge/forge/%s/unix_args.txt"):format(full)
local probe = io.open(OUT_DIR .. "/" .. args_file, "r")
if probe == nil then
    die("the installer did not write " .. args_file .. " (Forge before Minecraft 1.17 is not supported)")
end
probe:close()
if not sh(("ln -sfn %s %s"):format(quote(args_file), quote(OUT_DIR .. "/unix_args.txt"))) then
    die("cannot link unix_args.txt")
end
-- Scripts for running by hand; the entrypoint starts the server instead
sh(("rm -f %s %s"):format(quote(OUT_DIR .. "/run.sh"), quote(OUT_DIR .. "/run.bat")))
print("    Args file  : " .. args_file)
