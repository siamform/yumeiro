"""BUG-003 unit tests for jni_keep_check.py: python3 -m unittest discover -s .github/scripts -p 'test_*.py'

The tests write small dex files by hand (only the sections the checker reads), so no binary fixture is committed.
"""
import io
import os
import struct
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import jni_keep_check as j  # noqa: E402


def _uleb(v):
    out = bytearray()
    while True:
        b = v & 0x7F
        v >>= 7
        if v:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def _split(desc):
    """'(Ljava/lang/String;Z)V' -> (['Ljava/lang/String;', 'Z'], 'V')."""
    params, i, inner = [], 0, desc[1 : desc.index(")")]
    while i < len(inner):
        k = i
        while inner[k] == "[":
            k += 1
        k = inner.index(";", k) + 1 if inner[k] == "L" else k + 1
        params.append(inner[i:k])
        i = k
    return params, desc[desc.index(")") + 1 :]


def make_dex(defined, referenced=()):
    """A dex that defines `defined` members (in class_data) and only references `referenced` (ids, no class_data)."""
    members = list(defined) + list(referenced)
    strings, types, protos, fields, methods = set(), set(), [], [], []
    for cls, kind, name, desc in members:
        strings |= {cls, name}
        types.add(cls)
        if kind == "f":
            strings.add(desc)
            types.add(desc)
            fields.append((cls, name, desc))
        else:
            ps, ret = _split(desc)
            strings |= set(ps) | {ret, "V"}
            types |= set(ps) | {ret}
            if (ps, ret) not in protos:
                protos.append((ps, ret))
            methods.append((cls, name, desc))
    strings |= {"V"}
    strings, types = sorted(strings), sorted(types)
    si = {s: i for i, s in enumerate(strings)}
    ti = {t: i for i, t in enumerate(types)}
    pi = {("(" + "".join(p) + ")" + r): i for i, (p, r) in enumerate(protos)}

    head = 0x70
    off_s = head
    off_t = off_s + 4 * len(strings)
    off_p = off_t + 4 * len(types)
    off_f = off_p + 12 * len(protos)
    off_m = off_f + 8 * len(fields)
    classes = sorted({m[0] for m in defined})
    off_c = off_m + 8 * len(methods)
    data = off_c + 32 * len(classes)

    blob = bytearray(data)
    tail = bytearray()

    def put(b):
        nonlocal tail
        pos = data + len(tail)
        tail += b
        return pos

    for i, s in enumerate(strings):
        struct.pack_into("<I", blob, off_s + 4 * i, put(_uleb(len(s)) + s.encode() + b"\0"))
    for i, t in enumerate(types):
        struct.pack_into("<I", blob, off_t + 4 * i, si[t])
    for i, (ps, ret) in enumerate(protos):
        params_off = 0
        if ps:
            params_off = put(struct.pack("<I", len(ps)) + b"".join(struct.pack("<H", ti[p]) for p in ps) + b"\0\0")
        struct.pack_into("<3I", blob, off_p + 12 * i, si["V"], ti[ret], params_off)
    for i, (cls, name, desc) in enumerate(fields):
        struct.pack_into("<HHI", blob, off_f + 8 * i, ti[cls], ti[desc], si[name])
    for i, (cls, name, desc) in enumerate(methods):
        struct.pack_into("<HHI", blob, off_m + 8 * i, ti[cls], pi[desc], si[name])
    for c, cls in enumerate(classes):
        fs = [i for i, f in enumerate(fields) if f[0] == cls and (cls, "f", f[1], f[2]) in defined]
        ms = [i for i, m in enumerate(methods) if m[0] == cls and (cls, "m", m[1], m[2]) in defined]
        cd = _uleb(0) + _uleb(len(fs)) + _uleb(len(ms)) + _uleb(0)  # all fields instance, all methods direct
        prev = 0
        for i in fs:
            cd += _uleb(i - prev) + _uleb(0x2)
            prev = i
        prev = 0
        for i in ms:
            cd += _uleb(i - prev) + _uleb(0x2) + _uleb(0)
            prev = i
        struct.pack_into("<8I", blob, off_c + 32 * c, ti[cls], 1, 0, 0, 0, 0, put(cd), 0)
    blob[:8] = b"dex\n035\0"
    struct.pack_into("<12I", blob, 56, len(strings), off_s, len(types), off_t, len(protos), off_p,
                     len(fields), off_f, len(methods), off_m, len(classes), off_c)
    return bytes(blob + tail)


class JniKeepCheckTest(unittest.TestCase):
    def test_all_required_present_passes(self):
        self.assertEqual(j.missing_in([make_dex(j.REQUIRED)]), [])

    def test_one_removed_callback_is_reported(self):
        gone = (j.MPV, "m", "eventProperty", "(Ljava/lang/String;Z)V")  # the 2.7.3 abort message
        dex = make_dex([r for r in j.REQUIRED if r != gone])
        self.assertEqual(j.missing_in([dex]), [gone])

    def test_reference_without_definition_counts_as_missing(self):
        ref = (j.MPV, "f", "nativeHandle", "J")
        dex = make_dex([r for r in j.REQUIRED if r != ref], referenced=[ref])
        self.assertEqual(j.missing_in([dex]), [ref])

    def test_same_name_other_signature_does_not_count(self):
        want = (j.MPV, "m", "eventProperty", "(Ljava/lang/String;J)V")
        other = (j.MPV, "m", "eventProperty", "(Ljava/lang/String;I)V")
        dex = make_dex([r for r in j.REQUIRED if r != want] + [other])
        self.assertEqual(j.missing_in([dex]), [want])

    def test_members_split_over_two_dex_files_pass(self):
        half = len(j.REQUIRED) // 2
        self.assertEqual(j.missing_in([make_dex(j.REQUIRED[:half]), make_dex(j.REQUIRED[half:])]), [])

    def test_not_a_dex_raises(self):
        with self.assertRaises(ValueError):
            j.defined_members(b"PK\3\4" + bytes(200))

    def _apk(self, entries):
        fd, path = tempfile.mkstemp(suffix=".apk")
        os.close(fd)
        self.addCleanup(os.remove, path)
        with zipfile.ZipFile(path, "w") as z:
            for name, data in entries.items():
                z.writestr(name, data)
        return path

    def _run(self, *apks):
        out = io.StringIO()
        old, sys.stdout = sys.stdout, out
        try:
            code = j.main(["jni_keep_check.py", *apks])
        finally:
            sys.stdout = old
        return code, out.getvalue()

    def test_main_reads_every_classes_dex_of_the_apk(self):
        half = len(j.REQUIRED) // 2
        apk = self._apk({"classes.dex": make_dex(j.REQUIRED[:half]), "classes2.dex": make_dex(j.REQUIRED[half:]),
                         "lib/arm64-v8a/libplayer.so": b"\0"})
        code, out = self._run(apk)
        self.assertEqual(code, 0, out)
        self.assertIn("2 dex file(s)", out)

    def test_main_fails_when_any_apk_misses_members(self):
        good = self._apk({"classes.dex": make_dex(j.REQUIRED)})
        bad = self._apk({"classes.dex": make_dex(j.REQUIRED[1:])})
        code, out = self._run(good, bad)
        self.assertEqual(code, 1)
        self.assertIn("1 of 22", out)

    def test_main_fails_on_apk_without_dex(self):
        code, out = self._run(self._apk({"AndroidManifest.xml": b"x"}))
        self.assertEqual(code, 1)
        self.assertIn("no classes*.dex", out)

    def test_required_list_covers_the_abort_message_method(self):
        self.assertIn((j.MPV, "m", "eventProperty", "(Ljava/lang/String;Z)V"), j.REQUIRED)
        self.assertIn((j.MPV, "m", "eventProperty", "(Ljava/lang/String;)V"), j.REQUIRED)


if __name__ == "__main__":
    unittest.main()
