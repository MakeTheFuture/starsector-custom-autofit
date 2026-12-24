#!/bin/bash
# Compile, test, package and install CustomAutofit. Usage: tools/build.sh VERSION [--install]
set -eo pipefail
cd "$(dirname "$0")/.."
VER=${1:-1.4.7}
J=tools/jdk17/bin
CP=$(ls lib/*.jar | tr '\n' ':')${STARSECTOR_DIR:-/workspace/starsector-linux/starsector}/lwjgl_util.jar
rm -rf compiled/main compiled/test && mkdir -p compiled/main compiled/test
$J/javac --release 17 -Xlint:all,-serial -cp "$CP" -d compiled/main src/com/makethefuture/customautofit/*.java
$J/javac --release 17 -Xlint:all,-serial -cp "$CP:compiled/main" -d compiled/test test/com/makethefuture/customautofit/*.java
$J/java -cp "$CP:compiled/main:compiled/test" com.makethefuture.customautofit.CustomAutofitTestSuite | tee compiled/test-output.txt | tail -3
$J/jar --create --file release/CustomAutofit/jars/CustomAutofit.jar -C compiled/main .
rm -rf release/CustomAutofit/src/com && mkdir -p release/CustomAutofit/src/com/makethefuture/customautofit && cp src/com/makethefuture/customautofit/*.java release/CustomAutofit/src/com/makethefuture/customautofit/
# Bundle LunaLib icon + settings, root icon and license (source of truth: repo root / assets)
R=release/CustomAutofit
mkdir -p $R/data/config $R/graphics/icons
cp data/config/LunaSettingsConfig.json $R/data/config/
cp assets/icon.png $R/graphics/icons/custom_autofit_icon.png
cp assets/icon.png graphics/icons/custom_autofit_icon.png
cp assets/icon.png $R/icon.png
[ -f LICENSE ] && cp LICENSE $R/LICENSE
[ -f README.md ] && cp README.md $R/README.md
for f in $R/icon.png $R/graphics/icons/custom_autofit_icon.png $R/data/config/LunaSettingsConfig.json $R/LICENSE $R/mod_info.json $R/jars/CustomAutofit.jar; do [ -f "$f" ] || { echo "MISSING $f"; exit 1; }; done
grep -q '"version": "'$VER'"' $R/mod_info.json || { echo "mod_info.json version != $VER"; exit 1; }
ZIP=CustomAutofit-$VER-0.98.5a-RC10.zip
rm -f $ZIP && (cd release && python3 -c "import shutil,sys;shutil.make_archive('../'+sys.argv[1][:-4],'zip','.','CustomAutofit')" $ZIP)
ls -l $ZIP
if [ "$2" = "--install" ]; then
  M=${STARSECTOR_DIR:-/workspace/starsector-linux/starsector}/mods
  rm -rf $M/CustomAutofit && unzip -q $ZIP -d $M && echo installed
fi
