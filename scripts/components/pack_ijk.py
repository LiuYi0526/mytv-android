"""Build IJK ABI downloads from the pinned GSY AAR, without re-compressing native code."""
import argparse
import hashlib
import pathlib
import zipfile

VERSION = "12.0.0"
SHA256 = "4973fd8d7fe4fcb616fe928123841bb780715cbc67ed0eb8445ec9ed03dc922d"
ABIS = ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"]
LIBS = ["libijkffmpeg.so", "libijksdl.so", "libijkplayer.so"]


def pack(aar, output):
    data = aar.read_bytes()
    if hashlib.sha256(data).hexdigest() != SHA256:
        raise ValueError("Unexpected IJK AAR")
    output.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(aar) as archive:
        entries = archive.infolist()
        for abi in ABIS:
            prefix = f"jni/{abi}/"
            indices = [i for i, e in enumerate(entries) if e.filename.startswith(prefix) and not e.is_dir()]
            first, last = min(indices), max(indices)
            if sorted(e.filename for e in entries[first:last + 1]) != sorted(prefix + lib for lib in LIBS):
                raise ValueError(f"Unexpected layout for {abi}")
            start = entries[first].header_offset
            end = entries[last + 1].header_offset if last + 1 < len(entries) else archive.start_dir
            # Exact ZIP local records, also obtainable with an HTTP range request.
            part = data[start:end]
            (output / f"ijk-{VERSION}-{abi}.bin").write_bytes(part)
            digest = hashlib.sha256()
            for lib in LIBS:
                digest.update(archive.read(prefix + lib))
            print(f'"{abi}" to ComponentPackage({start}, {len(part)},')
            print(f'    "{hashlib.sha256(part).hexdigest()}",')
            print(f'    "{digest.hexdigest()}"),')


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("aar", type=pathlib.Path)
    parser.add_argument("output", type=pathlib.Path)
    args = parser.parse_args()
    pack(args.aar, args.output)
