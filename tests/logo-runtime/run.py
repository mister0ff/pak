#!/usr/bin/env python3
"""Run the real Android ImageView layout regression through Robolectric.

First resolve the Maven POM with dependency:build-classpath and pass its
classpath file as argv[1]. Android API 28/35 runtimes are resolved by Robolectric.
"""
import os,pathlib,re,subprocess,sys,urllib.parse,zipfile
here=pathlib.Path(__file__).resolve().parent
root=here.parents[1]
classpath=pathlib.Path(sys.argv[1]).read_text().strip().split(os.pathsep)
out=here/'target';out.mkdir(exist_ok=True)
jars=[]
for i,p in enumerate(classpath):
    if p.endswith('.aar'):
        dest=out/f'aar-{i}.jar'
        with zipfile.ZipFile(p) as z:dest.write_bytes(z.read('classes.jar'))
        jars.append(str(dest))
    else:jars.append(p)
cp=os.pathsep.join(jars)
classes=out/'classes';classes.mkdir(exist_ok=True)
sources = [root/'src/LogoLayout.java', here/'LogoLayoutTest.java']
tests = ['alastor.monet.LogoLayoutTest']
if len(sys.argv) > 2:
    base = pathlib.Path(sys.argv[2])/'app/src/main/java/org/levimc/launcher/core/mods/inbuilt/overlay'
    sources = list((root/'src').glob('*.java')) + [here/'LogoLayoutTest.java',here/'Menu17Test.java',here/'HostFixture.java']
    sources.extend(base/(name+'.java') for name in ('ModMenuGeometry','ModMenuTheme','ModMenuToggle','ModMenuPreferences'))
    # Only constructors of the unused dialog and themed wrapper are needed to compile the isolated host classes.
    shims = {
        'ContextThemeWrapper': 'package androidx.appcompat.view; public class ContextThemeWrapper extends android.view.ContextThemeWrapper { public ContextThemeWrapper(android.content.Context c,int theme) { super(c,theme); } }',
        'MaterialAlertDialogBuilder': 'package com.google.android.material.dialog; public class MaterialAlertDialogBuilder { public MaterialAlertDialogBuilder(android.content.Context c) {} }',
    }
    host = (base/'ModMenuTheme.java').read_text()
    names = sorted(set(re.findall(r'R[.]string[.](\w+)',host)))
    shims['R'] = ('package org.levimc.launcher; public class R { public static class style {public static final int Theme_Levi_ModMenu=1;} public static class string {' +
                  ''.join('public static final int '+name+'='+str(i+10)+';' for i,name in enumerate(names))+'}}')
    for name, body in shims.items():
        file = out/(name+'.java')
        file.write_text(body)
        sources.append(file)
    tests.append('alastor.monet.Menu17Test')
subprocess.run(['java','com.sun.tools.javac.Main','-cp',cp,'-d',str(classes),*map(str,sources)],check=True)
options=['-Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2']
proxy=urllib.parse.urlsplit(os.environ.get('HTTPS_PROXY',os.environ.get('https_proxy','')))
if proxy.hostname:
    options += ['-Dhttps.proxyHost='+proxy.hostname,'-Dhttps.proxyPort='+str(proxy.port or 80)]
subprocess.run(['java',*options,'-cp',str(classes)+os.pathsep+cp,'org.junit.runner.JUnitCore',*tests],check=True)
