#!/usr/bin/env python3
"""BUG-003 guard: members that native code looks up by name must still be in the release APK after R8.

libplayer.so (mpv-android-lib) finds MPV's private callbacks, its nativeHandle field and the MPVNode constructors
and value fields by name with JNI. Nothing in Java calls them, so R8 removes them unless app/proguard-rules.pro
keeps them; the app then aborts (SIGABRT, NoSuchMethodError) the first time a video goes to mpv. This reads every
classes*.dex of the APK and fails when a required class, method or field is not defined there.

Usage: jni_keep_check.py APK [APK ...]
The list below comes from the strings in libplayer.so and javap of mpv-android-lib-android 0.2.2; review it on
every mpv-android-lib upgrade.
"""
import struct
import sys
import zipfile

S = "Ljava/lang/String;"
N = "Lis/xyz/mpv/MPVNode;"
MPV = "Lis/xyz/mpv/MPV;"

# (class descriptor, kind, name, descriptor): kind "m" = method, "f" = field. Method descriptor = "(params)ret".
REQUIRED = [
    (MPV, "m", "eventProperty", f"({S})V"),
    (MPV, "m", "eventProperty", f"({S}Z)V"),
    (MPV, "m", "eventProperty", f"({S}J)V"),
    (MPV, "m", "eventProperty", f"({S}D)V"),
    (MPV, "m", "eventProperty", f"({S}{S})V"),
    (MPV, "m", "eventProperty", f"({S}{N})V"),
    (MPV, "m", "event", f"(I{N})V"),
    (MPV, "m", "logMessage", f"({S}I{S})V"),
    (MPV, "f", "nativeHandle", "J"),
    ("Lis/xyz/mpv/MPVNode$IntNode;", "m", "<init>", "(J)V"),
    ("Lis/xyz/mpv/MPVNode$IntNode;", "f", "value", "J"),
    ("Lis/xyz/mpv/MPVNode$DoubleNode;", "m", "<init>", "(D)V"),
    ("Lis/xyz/mpv/MPVNode$DoubleNode;", "f", "value", "D"),
    ("Lis/xyz/mpv/MPVNode$BooleanNode;", "m", "<init>", "(Z)V"),
    ("Lis/xyz/mpv/MPVNode$BooleanNode;", "f", "value", "Z"),
    ("Lis/xyz/mpv/MPVNode$StringNode;", "m", "<init>", f"({S})V"),
    ("Lis/xyz/mpv/MPVNode$StringNode;", "f", "value", S),
    ("Lis/xyz/mpv/MPVNode$MapNode;", "m", "<init>", "(Ljava/util/Map;)V"),
    ("Lis/xyz/mpv/MPVNode$MapNode;", "f", "value", "Ljava/util/Map;"),
    ("Lis/xyz/mpv/MPVNode$ArrayNode;", "m", "<init>", f"([{N})V"),
    ("Lis/xyz/mpv/MPVNode$ArrayNode;", "f", "value", f"[{N}"),
    ("Lis/xyz/mpv/MPVNode$None;", "f", "INSTANCE", "Lis/xyz/mpv/MPVNode$None;"),
]


def _uleb(buf, pos):
    result = shift = 0
    while True:
        b = buf[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        if b < 0x80:
            return result, pos
        shift += 7


def defined_members(dex):
    """Every (class, kind, name, descriptor) a dex file defines (class_data), not just references."""
    if dex[:4] != b"dex\n":
        raise ValueError("not a dex file")
    (sz_s, off_s, sz_t, off_t, sz_p, off_p, sz_f, off_f, sz_m, off_m, sz_c, off_c) = struct.unpack_from("<12I", dex, 56)

    def string(i):
        (data_off,) = struct.unpack_from("<I", dex, off_s + 4 * i)
        _, pos = _uleb(dex, data_off)  # utf16 length
        end = dex.index(b"\0", pos)
        return dex[pos:end].decode("utf-8", "replace")  # MUTF-8; descriptors and names here are ASCII

    def type_name(i):
        (sidx,) = struct.unpack_from("<I", dex, off_t + 4 * i)
        return string(sidx)

    def proto(i):
        _, ret, params_off = struct.unpack_from("<3I", dex, off_p + 12 * i)
        params = []
        if params_off:
            (n,) = struct.unpack_from("<I", dex, params_off)
            params = [type_name(t) for t in struct.unpack_from(f"<{n}H", dex, params_off + 4)]
        return "(" + "".join(params) + ")" + type_name(ret)

    def field(i):
        cls, typ, name = struct.unpack_from("<HHI", dex, off_f + 8 * i)
        return type_name(cls), "f", string(name), type_name(typ)

    def method(i):
        cls, pro, name = struct.unpack_from("<HHI", dex, off_m + 8 * i)
        return type_name(cls), "m", string(name), proto(pro)

    out = set()
    for c in range(sz_c):
        data_off = struct.unpack_from("<8I", dex, off_c + 32 * c)[6]
        if not data_off:
            continue
        pos = data_off
        counts = []
        for _ in range(4):  # static fields, instance fields, direct methods, virtual methods
            v, pos = _uleb(dex, pos)
            counts.append(v)
        for k, count in enumerate(counts):
            idx = 0
            for _ in range(count):
                diff, pos = _uleb(dex, pos)
                _, pos = _uleb(dex, pos)  # access flags
                if k >= 2:
                    _, pos = _uleb(dex, pos)  # code offset
                idx += diff
                out.add(field(idx) if k < 2 else method(idx))
    return out


def missing_in(dex_files):
    found = set()
    for dex in dex_files:
        found |= defined_members(dex)
    return [r for r in REQUIRED if r not in found]


def apk_dex_files(path):
    with zipfile.ZipFile(path) as z:
        names = sorted(n for n in z.namelist() if n.startswith("classes") and n.endswith(".dex"))
        return [z.read(n) for n in names]


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    bad = False
    for apk in argv[1:]:
        dexes = apk_dex_files(apk)
        if not dexes:
            print(f"FAIL {apk}: no classes*.dex")
            bad = True
            continue
        miss = missing_in(dexes)
        if miss:
            bad = True
            print(f"FAIL {apk}: {len(miss)} of {len(REQUIRED)} JNI members were removed by R8 (see BUG-003):")
            for cls, kind, name, desc in miss:
                print(f"  {'method' if kind == 'm' else 'field '} {cls}{name}{'' if kind == 'm' else ':'}{desc}")
        else:
            print(f"OK   {apk}: all {len(REQUIRED)} JNI members present in {len(dexes)} dex file(s)")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
