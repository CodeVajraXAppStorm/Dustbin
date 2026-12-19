#!/bin/bash
set -e
A=android/app/src/main
mkdir -p $A/java/com/vault/recycle
cp android-overlay/java/*.java $A/java/com/vault/recycle/
cp -r android-overlay/res/. $A/res/
python3 - <<'PY'
p='android/app/src/main/AndroidManifest.xml'
s=open(p,encoding='utf-8').read()
f=open('android-overlay/intent-filters.xml',encoding='utf-8').read()
if 'SEND_MULTIPLE' not in s:
    s=s.replace('</activity>',f+'\n</activity>',1)
open(p,'w',encoding='utf-8').write(s)
PY
sed -i 's/android:allowBackup="true"/android:allowBackup="false"/' $A/AndroidManifest.xml
sed -i 's/minSdkVersion = [0-9]*/minSdkVersion = 29/' android/variables.gradle
echo "patched OK"
