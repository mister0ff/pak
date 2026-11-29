#!/usr/bin/env python3
"""Check executable packaging and exact-release integration contracts."""
import hashlib,json,os,pathlib,re,struct,subprocess,sys,zipfile,zlib
import xml.etree.ElementTree as ET
root=pathlib.Path(__file__).resolve().parents[1]
upstream=pathlib.Path(sys.argv[1]) if len(sys.argv)>1 else root.parent/'upstream'
lib=root/'build/libmonet_menu.so'
ndk=pathlib.Path(os.environ.get('ANDROID_NDK_HOME',str(root.parent/'toolchain/android-ndk-r28c')))
readelf=ndk/'toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf'
elf=lib.read_bytes()
assert elf[:5]==b'\x7fELF\x02'
assert struct.unpack_from('<H',elf,18)[0]==183,'Not ARM64'
phoff=struct.unpack_from('<Q',elf,32)[0]
entsize,count=struct.unpack_from('<HH',elf,54)
loads=0
for i in range(count):
    p=struct.unpack_from('<IIQQQQQQ',elf,phoff+i*entsize)
    if p[0]==1:
        loads+=1
        assert p[7]>=16384,'ELF segment is not 16 KB aligned'
        assert p[2]%p[7]==p[3]%p[7],'Invalid segment alignment'
        assert p[1]&3!=3,'Writable executable segment'
assert loads>0
syms=subprocess.check_output([str(readelf),'--dyn-syms',str(lib)],text=True)
for symbol in ['PLMod_Load','PLMod_Enable','PLMod_Disable','PLMod_Unload']:
    assert re.search(r'GLOBAL\s+DEFAULT\s+\d+\s+'+symbol+r'\b',syms),symbol
deps=subprocess.check_output([str(readelf),'-d',str(lib)],text=True)
assert 'libc++_shared.so' not in deps and 'libpreloader.so' not in deps
dex=(root/'build/dex/classes.dex').read_bytes()
assert dex[:8]==b'dex\n039\x00',dex[:8]
assert struct.unpack_from('<I',dex,32)[0]==len(dex)
assert struct.unpack_from('<I',dex,8)[0]==zlib.adler32(dex[12:])&0xffffffff
assert dex[12:32]==hashlib.sha1(dex[32:]).digest()
assert dex in elf,'DEX payload not embedded'
source=(root/'src/MonetMenu.java').read_text()
if (upstream/'app/src/main/java/org/levimc/launcher/core/mods/inbuilt/overlay/InbuiltOverlayManager.java').exists():
    base=upstream/'app/src/main/java/org/levimc/launcher/core/mods/inbuilt/overlay'
    for name,fields in {'InbuiltOverlayManager':{'activity':'Activity','modMenuOverlay':'ModMenuOverlay','modMenuButton':'ModMenuButton'},
                        'ModMenuOverlay':{'overlayView':'View','activeSection':'MenuSection','activeFilter':'ModuleFilter'},
                        'ModMenuButton':{'buttonView':'View'}}.items():
        text=(base/(name+'.java')).read_text()
        for field,kind in fields.items():
            assert re.search(r'private\s+(?:final\s+)?'+kind+r'\s+'+field+r'\s*[;=]',text),(name,field,kind)
    manager=(base/'InbuiltOverlayManager.java').read_text()
    menu=(base/'ModMenuOverlay.java').read_text()
    assert re.search(r'public\s+static\s+InbuiltOverlayManager\s+getInstance\(\)',manager)
    assert re.search(r'public\s+void\s+hide\(\)',menu)
    for kind,values in {'MenuSection':['MODULES','SETTINGS','CONFIG','HUD_EDITOR'],
                        'ModuleFilter':['ALL','FAVORITES','ENABLED','INBUILT','EXTERNAL']}.items():
        body=re.search(r'enum\s+'+kind+r'\s*\{([^}]+)\}',menu).group(1)
        assert all(re.search(r'\b'+value+r'\b',body) for value in values),(kind,values)
    layouts='\n'.join(p.read_text() for p in (upstream/'app/src/main/res/layout').glob('*.xml'))
    for name in re.findall(r'\bid\("([^\"]+)"\)',source):
        assert '@+id/'+name in layouts,name
    ns='{http://schemas.android.com/apk/res/android}'
    nodes={}
    for p in (upstream/'app/src/main/res/layout').glob('*.xml'):
        for node in ET.parse(p).getroot().iter():
            ident=node.attrib.get(ns+'id','').removeprefix('@+id/')
            if ident:nodes[ident]=node
    for name,kind in {'mod_menu_logo':'ImageView','mod_menu_fab':'ImageButton',
                      'settings_container':'ScrollView','mod_card_name':'TextView',
                      'mod_card_status':'TextView','btn_close_menu':'ImageButton',
                      'compact_filter_selector':'TextView'}.items():
        assert nodes[name].tag==kind,(name,nodes[name].tag,kind)
    assert list(nodes['settings_container'])[0].tag=='LinearLayout'
    assert '-keep,includedescriptorclasses class org.levimc.** { *; }' in (upstream/'app/proguard-rules.pro').read_text()
    if (base/'ModMenuTheme.java').exists():
        skin=(root/'src/Menu17.java').read_text()
        ids=(upstream/'app/src/main/res/values/mod_menu_ids.xml').read_text()
        for name in re.findall(r'resource\("([^"]+)"\)',skin):
            assert '@+id/'+name in layouts or f'name="{name}"' in ids,name
        src=(base/'ModMenuTheme.java').read_text()
        assert 'static int[] colors(int index, boolean dark)' in src
        for i,role in enumerate(('surface','sidebar','raised','selected','outline','text','secondary')):
            assert f'{role} = palette[{i}]' in src,role
        assert 'palette[7]' in src and 'new ModMenuTheme(menuContext)' in menu
        assert 'private void rebuildAppearance()' in menu and 'root.removeAllViews()' in menu
        assert 'setId(R.id.setting_menu_palette)' in (base/'ModMenuSettingsView.java').read_text()
    print('Supplied launcher source fields and menu resource IDs: passed')
else:print('Source contract check skipped: pass the inspected upstream source directory')
version=json.loads((root/'manifest.json').read_text())['version']
pack=root/'dist'/f'Monet-Menu-{version}.levipack' 
with zipfile.ZipFile(pack) as z:
    assert z.testzip() is None
    assert set(z.namelist())=={'manifest.json','libmonet_menu.so','README.txt'}
    m=json.loads(z.read('manifest.json'))
    assert m['type']=='preload-native' and m['entry']=='libmonet_menu.so'
    assert z.read(m['entry'])==elf
print('ARM64, lifecycle exports, 16 KB alignment, dependencies, embedded DEX and .levipack: passed')
