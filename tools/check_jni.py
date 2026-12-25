#!/usr/bin/env python3
"""Checks that every native method of the engine has an implementation.

The Java and native halves of the engine come from different places: this repository, Amethyst's
LWJGL builds and Vivecraft. The JVM only finds a missing function when the game calls it, so run
this after each update of the vendored code:

    ./gradlew assembleRelease
    tools/check_jni.py build/outputs/aar/Pojlib-release.aar [vivecraft.jar ...]
"""
import io
import struct
import sys
import zipfile

ACC_NATIVE = 0x0100
# These are only used on other systems. The ones of Vivecraft are Windows drivers for treadmills.
OTHER_SYSTEMS = ("org/vivecraft/client_vr/utils/external/",
                 "org/lwjgl/system/windows/", "org/lwjgl/system/macosx/", "org/lwjgl/system/freebsd/", "org/lwjgl/opengl/WGL")
# Declared by Amethyst's LWJGL, but nothing calls it
UNUSED = {"org/lwjgl/glfw/CallbackBridge.nativeSendData", "org/lwjgl/util/vma/Vma.nvmaGetMemoryWin32Handle"}


def native_methods(data):
    """Returns the class name and the names of the native methods of a class file"""
    pool, position = {}, 10
    count, = struct.unpack_from(">H", data, 8)
    sizes = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
    index = 1
    while index < count:
        tag = data[position]
        if tag == 1:
            length, = struct.unpack_from(">H", data, position + 1)
            pool[index] = data[position + 3:position + 3 + length].decode("utf-8", "replace")
            position += 3 + length
        else:
            if tag == 7:
                pool[index] = struct.unpack_from(">H", data, position + 1)[0]
            position += 1 + sizes[tag]
        index += 2 if tag in (5, 6) else 1

    this_class, = struct.unpack_from(">H", data, position + 2)
    interfaces, = struct.unpack_from(">H", data, position + 6)
    position += 8 + 2 * interfaces

    def members(position):
        result = []
        count, = struct.unpack_from(">H", data, position)
        position += 2
        for _ in range(count):
            access, name, _, attributes = struct.unpack_from(">HHHH", data, position)
            position += 8
            for _ in range(attributes):
                position += 6 + struct.unpack_from(">I", data, position + 2)[0]
            result.append((access, pool[name]))
        return result, position

    _, position = members(position)
    methods, _ = members(position)
    return pool[pool[this_class]], {name for access, name in methods if access & ACC_NATIVE}


def exports(data):
    """Returns the names of the functions that a 64 bit ELF library defines"""
    sections, = struct.unpack_from("<Q", data, 0x28)
    entry_size, entries = struct.unpack_from("<HH", data, 0x3A)
    headers = [struct.unpack_from("<IIQQQQIIQQ", data, sections + i * entry_size) for i in range(entries)]
    names = set()
    for header in headers:
        if header[1] != 11:  # SHT_DYNSYM
            continue
        strings = headers[header[6]][4]
        for offset in range(header[4], header[4] + header[5], 24):
            name, _, _, section = struct.unpack_from("<IBBH", data, offset)
            if section:
                start = strings + name
                names.add(data[start:data.index(b"\0", start)].decode())
    return names


def mangle(name):
    result = ""
    for char in name:
        if char == "/":
            result += "_"
        elif char == "_":
            result += "_1"
        elif char.isascii() and char.isalnum():
            result += char
        else:
            result += "_0%04x" % ord(char)
    return result


def is_registered(method, libraries):
    """Whether a library has the name as a string, which it needs to register it with RegisterNatives"""
    return any(b"\0" + method.encode() + b"\0" in data for data in libraries)


def check(title, jars, libraries):
    functions = set().union(*(exports(data) for data in libraries))
    checked, registered, missing = 0, 0, []
    for jar in jars:
        with zipfile.ZipFile(io.BytesIO(jar)) as archive:
            for entry in archive.namelist():
                if not entry.endswith(".class") or entry.startswith("META-INF/"):
                    continue
                if entry.startswith(OTHER_SYSTEMS):
                    continue
                class_name, methods = native_methods(archive.read(entry))
                for method in methods:
                    if class_name + "." + method in UNUSED:
                        continue
                    checked += 1
                    symbol = "Java_" + mangle(class_name) + "_" + mangle(method)
                    # Overloaded methods have their signature after two underscores
                    if symbol in functions or any(f.startswith(symbol + "__") for f in functions):
                        continue
                    if is_registered(method, libraries):
                        registered += 1
                    else:
                        missing.append(class_name.replace("/", ".") + "." + method)
    print(f"{title}: {checked} native methods, {registered} registered at runtime, {len(missing)} without an implementation")
    for name in sorted(missing):
        print("  " + name)
    return missing


def main():
    with zipfile.ZipFile(sys.argv[1]) as aar:
        files = {name: aar.read(name) for name in aar.namelist()}

    def select(start, end):
        return [data for name, data in files.items() if name.startswith(start) and name.endswith(end)]

    app_libraries = select("jni/arm64-v8a/", ".so")
    missing = check("Launcher", [files["classes.jar"]], app_libraries)
    missing += check("Bridge", select("assets/components/bridge/", ".jar"), app_libraries)
    for version in ("3.3.3", "3.4.1"):
        missing += check("LWJGL " + version, select(f"assets/components/lwjgl3/{version}/", ".jar"),
                         app_libraries + select(f"assets/components/lwjgl-{version}-natives/", ".so"))
    for path in sys.argv[2:]:
        with open(path, "rb") as file:
            missing += check(path, [file.read()], app_libraries + select("assets/components/lwjgl-3.3.3-natives/", ".so"))
    sys.exit(1 if missing else 0)


if __name__ == "__main__":
    main()
