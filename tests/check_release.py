"""Verify the reflected classes and resource names in the published Levi 1.7.0 APK."""
import argparse
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    parser.add_argument('build_tools', type=Path, help='Android build-tools folder containing aapt2 and dexdump')
    args = parser.parse_args()
    prefix = 'Lorg/levimc/launcher/core/mods/inbuilt/overlay/'
    expected = {
        'InbuiltOverlayManager': {'activity': 'Landroid/app/Activity;', 'modMenuOverlay': prefix+'ModMenuOverlay;',
                                 'modMenuButton': prefix+'ModMenuButton;', 'getInstance': '()'+prefix+'InbuiltOverlayManager;'},
        'ModMenuOverlay': {'overlayView': 'Landroid/view/View;', 'preferences': prefix+'ModMenuPreferences;',
                           'activeSection': prefix+'ModMenuOverlay$MenuSection;', 'activeFilter': prefix+'ModMenuOverlay$ModuleFilter;',
                           'rebuildAppearance': '()V', 'hide': '()V'},
        'ModMenuButton': {'buttonView': 'Landroid/view/View;'},
        'ModMenuTheme': {'colors': '(IZ)[I', 'PRESET_IDS': '[Ljava/lang/String;', 'text': 'I', 'accent': 'I',
                         'selected': 'I', '<init>': '(Landroid/content/Context;)V'},
        'ModMenuPreferences': {'palette': '()I', 'setPalette': '(I)V'},
    }
    required = {(prefix+c+';', n, t) for c, entries in expected.items() for n, t in entries.items()}
    badging = subprocess.check_output([args.build_tools/'aapt2', 'dump', 'badging', args.apk], text=True)
    assert "name='org.levimc.launcher'" in badging.splitlines()[0] and "versionName='1.7.0'" in badging.splitlines()[0]
    resources = subprocess.check_output([args.build_tools/'aapt2', 'dump', 'resources', args.apk], text=True)
    for name in ['mod_menu_fab', 'mod_menu_logo', 'setting_menu_palette']:
        assert re.search(r' id/'+name+r'$', resources, re.M), name
    with zipfile.ZipFile(args.apk) as apk, tempfile.TemporaryDirectory() as directory:
        for item in apk.namelist():
            if not re.fullmatch(r'classes\d*\.dex', item):
                continue
            dex = Path(apk.extract(item, directory))
            with subprocess.Popen([args.build_tools/'dexdump', '-n', dex], stdout=subprocess.PIPE,
                                  text=True, errors='replace') as proc:
                owner = member = None
                for line in proc.stdout:
                    if line.startswith('  Class descriptor'):
                        owner = line.strip().split("'")[1]
                    elif owner and owner.startswith(prefix):
                        if line.startswith('      name '):
                            member = line.strip().split("'")[1]
                        elif line.startswith('      type ') and member:
                            required.discard((owner,member,line.strip().split("'")[1]))
                            member = None
                if proc.wait(): raise RuntimeError('dexdump failed')
    assert not required, sorted(required)
    print('Published ARM64 APK: launcher version, resource IDs and all reflected member signatures passed.')


if __name__ == '__main__':
    main()
