"""Verify the actual release archives, including the classes rewritten by Shade."""
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

VERSION = sys.argv[1]
PACKAGE = "jp/wolfx/mceew/"
PREFIX = {"core": "mceew-core", "bukkit": "MCEEW", "velocity": "MCEEW-Velocity", "bungeecord": "MCEEW-BungeeCord"}
FORBIDDEN = {
    "core": rb"org/bukkit|io/papermc|dev/folia|com/velocitypowered|net/md_5|net/kyori/adventure|org/bstats|org/slf4j",
    "velocity": rb"com/velocitypowered/proxy/|java/lang/reflect|MinecraftPacket",
    "bungeecord": rb"io/github/waterfallmc/|net/md_5/bungee/protocol/|org/bukkit/|com/velocitypowered/|sun/misc/Unsafe|jdk/internal/misc/Unsafe|sun/reflect/ReflectionFactory|java/lang/reflect/|net/luckperms/|dev/simplix/protocolize/|org/bstats/",
}


def product_classes(platform):
    output = Path(f"mceew-{platform}/target/classes")
    return {p.relative_to(output).as_posix() for p in output.rglob("*.class")}


def inspect(platform, core_classes):
    directory = Path(f"mceew-{platform}/target")
    prefix = PREFIX[platform]
    jar = directory / f"{prefix}-{VERSION}.jar"
    if list(directory.glob(f"{prefix}-*.jar")) != [jar]:
        sys.exit(f"Expected exactly one {platform} artifact named {jar}")
    own = product_classes(platform)
    if not own:
        sys.exit(f"No compiled {platform} classes")
    libs = PACKAGE + ("" if platform == "bukkit" else platform + "/") + "libs/"
    bundled = [] if platform == "core" else ["gson/", "bstats/"]
    if platform in ("velocity", "bungeecord"):
        bundled.append("snakeyaml/")
    with ZipFile(jar) as archive:
        entries = Counter(archive.namelist())
        for entry, count in entries.items():
            if count != 1:
                sys.exit(f"{jar}: duplicate {entry}")
            if re.search(r"^(?:runtime-smoke|websocket|wolfx|config-history|jp/wolfx/mceew/testing)/"
                         r"|/[^/$]*Test(?:\$[^/]*)?\.class$|(?i:\.jar$|^META-INF/.*\.(?:SF|RSA|DSA)$)", entry):
                sys.exit(f"{jar}: unexpected {entry}")
            if not entry.endswith(".class"):
                continue
            data = archive.read(entry)
            major = int.from_bytes(data[6:8], "big")
            if entry in core_classes and entry.startswith(PACKAGE):
                owner = "core"
                expected = 55
            elif entry in own and entry.startswith(PACKAGE):
                owner = platform
                expected = 61 if platform == "velocity" else 55
            elif entry.startswith(tuple(libs + name for name in bundled)):
                if re.match(re.escape(libs) + r"bstats/(bukkit|velocity|bungeecord)/", entry) and not entry.startswith(libs + f"bstats/{platform}/"):
                    sys.exit(f"{jar}: wrong bStats adapter {entry}")
                if major > (61 if platform == "velocity" else 55):
                    sys.exit(f"{jar}: bundled {entry} requires class version {major}")
                continue
            else:
                sys.exit(f"{jar}: unexpected class {entry}")
            if major != expected:
                sys.exit(f"{jar}: {entry} targets {major}, expected {expected}")
            if owner in FORBIDDEN and re.search(FORBIDDEN[owner], data):
                sys.exit(f"{jar}: {entry} references a prohibited API")
        history = PACKAGE + "previous-message-defaults.json"
        translations = {PACKAGE + f"i18n/{bundle}-{tag}.properties"
                        for bundle in ("messages", "comments") for tag in ("en", "ja", "zh-CN", "zh-TW")}
        required = own | core_classes | {history} | translations
        if platform == "core":
            if any(key in entries for key in ("plugin.yml", "bungee.yml", "velocity-plugin.json", "config.yml")):
                sys.exit(f"{jar}: core contains platform metadata")
        else:
            required.update(libs + name for name in ("gson/Gson.class", "bstats/MetricsBase.class", f"bstats/{platform}/Metrics.class"))
            if platform != "bukkit":
                required.add(libs + "snakeyaml/Yaml.class")
            if platform == "velocity":
                required.add(libs + "bstats/velocity/Metrics$Factory.class")
        missing = required.difference(entries)
        if missing:
            sys.exit(f"{jar}: missing {sorted(missing)}")
        for resource in translations | {history}:
            if archive.read(resource) != (Path("mceew-core/target/classes") / resource).read_bytes():
                sys.exit(f"{jar}: {resource} differs from the Maven-tested resource")
    print(f"Verified {jar}", flush=True)
    return jar


core_classes = product_classes("core")
inspect("core", core_classes)
for platform in ("bukkit", "velocity", "bungeecord"):
    jar = inspect(platform, core_classes)
    subprocess.run(["ruby", ".github/scripts/check-platform-jar.rb", platform, jar, VERSION], check=True)
