#!/usr/bin/env python3
"""Checks that Vivecraft only uses LWJGL methods and fields that exist.

Vivecraft is compiled against QuestCraft's old fork of LWJGL and brings some modules of it. The JVM only
finds a missing method when the game calls it, so run this after each update of Vivecraft or LWJGL:

    ./gradlew assembleRelease
    tools/check_linkage.py [--lwjgl 3.4.3] build/outputs/aar/Pojlib-release.aar vivecraft.jar ...

The default is LWJGL 3.3.3. Minecraft 26.2 runs with 3.4.1, and newer versions with 3.4.3.
"""
import argparse
import io
import json
import struct
import sys
import zipfile

from check_jni import lwjgl_jars

PATCHED = "assets/mojolauncher/lwjgl-3.3.3-vivecraft.jar"
# LWJGL's Vulkan module isn't part of the game before 26.2, and Vivecraft doesn't use it with OpenGL
IGNORED = ("org/lwjgl/vulkan/", "org/lwjgl/util/vma/")
OBJECT_METHODS = {"getClass", "hashCode", "equals", "toString", "clone", "wait", "notify", "notifyAll"}
CONSTANT_SIZES = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}


def parse(data):
    """Returns the name, the parents, the members and the used members of a class file"""
    pool, position, index = {}, 10, 1
    count, = struct.unpack_from(">H", data, 8)
    while index < count:
        tag = data[position]
        if tag == 1:
            length, = struct.unpack_from(">H", data, position + 1)
            pool[index] = data[position + 3:position + 3 + length].decode("utf-8", "replace")
            position += 3 + length
        else:
            if tag == 7:
                pool[index] = struct.unpack_from(">H", data, position + 1)[0]
            elif tag in (9, 10, 11, 12):
                pool[index] = (tag,) + struct.unpack_from(">HH", data, position + 1)
            position += 1 + CONSTANT_SIZES[tag]
        index += 2 if tag in (5, 6) else 1

    _, this, parent, interfaces = struct.unpack_from(">HHHH", data, position)
    parents = [parent] if parent else []
    parents += struct.unpack_from(">%dH" % interfaces, data, position + 8)
    position += 8 + 2 * interfaces

    members = set()
    for _ in range(2):  # Fields, then methods
        count, = struct.unpack_from(">H", data, position)
        position += 2
        for _ in range(count):
            _, name, descriptor, attributes = struct.unpack_from(">HHHH", data, position)
            position += 8
            members.add((pool[name], pool[descriptor]))
            for _ in range(attributes):
                position += 6 + struct.unpack_from(">I", data, position + 2)[0]

    used = set()
    for entry in pool.values():
        if isinstance(entry, tuple) and entry[0] != 12:
            _, name, descriptor = pool[entry[2]]
            used.add((pool[pool[entry[1]]], pool[name], pool[descriptor]))
    return pool[pool[this]], [pool[pool[p]] for p in parents], members, used


def classes(jar):
    """Goes through the classes of a jar and of the jars inside it"""
    with zipfile.ZipFile(io.BytesIO(jar)) as archive:
        for entry in archive.namelist():
            if entry.endswith(".jar"):
                yield from classes(archive.read(entry))
            elif entry.endswith(".class") and not entry.startswith("META-INF/") and not entry.endswith("module-info.class"):
                yield parse(archive.read(entry))


def exists(owner, name, descriptor, known):
    remaining = [owner]
    while remaining:
        current = remaining.pop()
        if current not in known:
            # A parent from Java or the game, which this can't look into
            if current != "java/lang/Object" and not current.startswith("org/lwjgl/"):
                return True
            continue
        parents, members = known[current]
        if (name, descriptor) in members:
            return True
        remaining += parents
    return name in OBJECT_METHODS


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--lwjgl", default="3.3.3")
    parser.add_argument("aar")
    parser.add_argument("vivecraft", nargs="+")
    arguments = parser.parse_args()

    with zipfile.ZipFile(arguments.aar) as aar:
        substitutions = json.loads(aar.read("assets/mojolauncher/substitutions.json"))
        patched = aar.read(PATCHED)
    lwjgl = {}
    # The patched core comes last, so that it replaces the original
    jars = lwjgl_jars(substitutions, arguments.lwjgl)[0]
    if arguments.lwjgl == "3.3.3":
        jars.append(patched)
    for jar in jars:
        lwjgl.update({name: (parents, members) for name, parents, members, _ in classes(jar)})

    failed = False
    for path in arguments.vivecraft:
        with open(path, "rb") as file:
            vivecraft = list(classes(file.read()))
        # The game's own LWJGL comes before the one inside of Vivecraft
        known = {name: (parents, members) for name, parents, members, _ in vivecraft}
        known.update(lwjgl)
        missing = {}
        for name, _, _, used in vivecraft:
            # The OpenVR module inside is for LWJGL 3.3, and QuestCraft uses OpenXR
            if arguments.lwjgl != "3.3.3" and name.startswith("org/lwjgl/openvr/"):
                continue
            for owner, member, descriptor in used:
                if owner.startswith("org/lwjgl/") and not owner.startswith(IGNORED) and not exists(owner, member, descriptor, known):
                    missing.setdefault(f"{owner.replace('/', '.')}.{member}{descriptor}", []).append(name)
        print(f"{path}: {len(vivecraft)} classes, {len(missing)} missing members")
        for member, users in sorted(missing.items()):
            print(f"  {member}, used by {len(users)} classes such as {users[0]}")
        failed |= bool(missing)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
