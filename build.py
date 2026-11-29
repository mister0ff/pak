#!/usr/bin/env python3
"""Build an ARM64 .levipack with a self-contained DEX payload, without Gradle."""
import hashlib, json, os, pathlib, shutil, subprocess, zipfile

ROOT=pathlib.Path(__file__).resolve().parent
TOOLS=ROOT.parent/'toolchain'
BUILD=ROOT/'build'
OUT=ROOT/'dist'
NDK=pathlib.Path(os.environ.get('ANDROID_NDK_HOME',str(TOOLS/'android-ndk-r28c')))
ANDROID=pathlib.Path(os.environ.get('ANDROID_JAR',str(TOOLS/'android.jar')))
D8=pathlib.Path(os.environ.get('D8_JAR',str(TOOLS/'d8.jar')))
JAVA=os.environ.get('JAVA','java')
def run(args):
    subprocess.run([str(x) for x in args],check=True,cwd=ROOT)

def main():
    for p in [ANDROID,D8,NDK/'toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android28-clang++']:
        if not p.exists():raise SystemExit(f'Missing build tool: {p}. Set ANDROID_JAR, D8_JAR and ANDROID_NDK_HOME.')
    if BUILD.exists():shutil.rmtree(BUILD)
    (BUILD/'classes').mkdir(parents=True);(BUILD/'dex').mkdir();OUT.mkdir(exist_ok=True)
    sources=sorted((ROOT/'src').glob('*.java'))
    run([JAVA,'com.sun.tools.javac.Main','-source','8','-target','8','-Xlint:-options','-classpath',ANDROID,'-d',BUILD/'classes',*sources])
    classes=sorted((BUILD/'classes').rglob('*.class'))
    run([JAVA,'-cp',D8,'com.android.tools.r8.D8','--release','--min-api','28','--lib',ANDROID,'--output',BUILD/'dex',*classes])
    dex=(BUILD/'dex/classes.dex').read_bytes()
    if not dex.startswith(b'dex\n'):raise SystemExit('Invalid DEX output')
    payload=BUILD/'payload.cpp'
    payload.write_text('#include <cstddef>\nalignas(8) extern const unsigned char monet_dex[] = {\n'+',\n'.join(','.join(str(x) for x in dex[i:i+24]) for i in range(0,len(dex),24))+'\n};\nextern const unsigned int monet_dex_size = sizeof(monet_dex);\n')
    compiler=NDK/'toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android28-clang++'
    lib=BUILD/'libmonet_menu.so'
    run([compiler,'-std=c++17','-shared','-fPIC','-O2','-fvisibility=hidden','-fno-exceptions','-fno-rtti','-static-libstdc++','-Wl,-z,max-page-size=16384','-Wl,-z,common-page-size=4096','-Wl,-z,relro,-z,now','-Wl,--no-undefined','-Wl,--build-id=sha1',ROOT/'src/loader.cpp',payload,'-llog','-o',lib])
    run([NDK/'toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip','--strip-unneeded',lib])
    version=json.loads((ROOT/'manifest.json').read_text())['version']
    output=OUT/f'Monet-Menu-{version}.levipack'
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as z:
        z.write(ROOT/'manifest.json','manifest.json');z.write(lib,'libmonet_menu.so');z.write(ROOT/'README.txt','README.txt')
    print(f'Built {output} ({output.stat().st_size:,} bytes)')
    print('SHA256 '+hashlib.sha256(output.read_bytes()).hexdigest())
if __name__=='__main__':main()
