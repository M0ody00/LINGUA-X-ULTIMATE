#!/usr/bin/env python3
"""Audit release candidates without weakening offline assets or device ABI coverage."""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile

# AGP regenerates these two ART profiles against the resulting DEX. Their
# hashes are reported, but need not match when code is optimized.
GENERATED_PROFILES = frozenset(('assets/dexopt/baseline.prof',
                                'assets/dexopt/baseline.profm'))

def inspect(path):
    groups = {}
    with ZipFile(path) as apk:
        entries = {member.filename: member for member in apk.infolist() if not member.is_dir()}
        for name, member in entries.items():
            parts = name.split('/')
            group = '/'.join(parts[:2]) if len(parts) > 2 and parts[0] == 'lib' else parts[0] if len(parts) > 1 else 'root'
            groups[group] = groups.get(group, 0) + member.compress_size
        assets = {name: hashlib.sha256(apk.read(name)).hexdigest()
                  for name in entries
                  if name.startswith('assets/') and name not in GENERATED_PROFILES}
        profiles = {name: hashlib.sha256(apk.read(name)).hexdigest()
                    for name in entries.keys() & GENERATED_PROFILES}
        natives = {name: hashlib.sha256(apk.read(name)).hexdigest()
                   for name in entries if name.startswith('lib/') and name.endswith('.so')}
        assert 'assets/index.html' in assets, 'Offline app entry missing'
    return {'apk_bytes': Path(path).stat().st_size, 'compressed_entry_bytes': groups,
            'assets': assets, 'generated_art_profiles': profiles, 'native_libraries': natives}

def compare(base, candidate):
    if base['assets'] != candidate['assets']:
        old, new = base['assets'], candidate['assets']
        diff = {'missing': sorted(old.keys() - new.keys()),
                'added': sorted(new.keys() - old.keys()),
                'changed': sorted(k for k in old.keys() & new.keys() if old[k] != new[k])}
        raise SystemExit('Offline asset inventory differs: ' + json.dumps(diff, sort_keys=True))
    if base['generated_art_profiles'].keys() != candidate['generated_art_profiles'].keys():
        raise SystemExit('Generated ART profiles were added or lost')
    if base['native_libraries'] != candidate['native_libraries']:
        old, new = base['native_libraries'], candidate['native_libraries']
        diff = {'missing': sorted(old.keys() - new.keys()),
                'added': sorted(new.keys() - old.keys()),
                'changed': sorted(k for k in old.keys() & new.keys() if old[k] != new[k])}
        raise SystemExit('Native library inventory differs: ' + json.dumps(diff, sort_keys=True))
    return base['apk_bytes'] - candidate['apk_bytes']

if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('baseline')
    parser.add_argument('optimized', nargs='?')
    args = parser.parse_args()
    base = inspect(args.baseline)
    result = {'baseline': base}
    if args.optimized:
        opt = inspect(args.optimized)
        result.update(optimized=opt, saved_bytes=compare(base, opt))
    print(json.dumps(result, indent=2, sort_keys=True))
