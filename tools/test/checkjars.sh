# checkjars.sh: the 1.20.1 jar calls nothing by an unmapped name; both jars hold sound JSON and no foreign or test classes
S=/e/Projects/AsterianAstral/build/t/scan120; J="/c/Program Files/Eclipse Adoptium/jdk-21.0.13.9-hotspot/bin"; T=/e/Projects/AsterianAstral/tools/test
(rm -rf $S/x && mkdir -p $S/x && cd $S/x && "$J/jar" xf /e/Projects/AsterianAstral/dist/asterian_astral-1.0.0-forge-1.20.1.jar && find . -name '*.class' | sed 's|^\./||;s|\.class$||;s|/|.|g' > ../classes.txt && "$J/javap" -c -p -cp . $(cat ../classes.txt) > ../dump.txt 2>&1; cd .. && python -I $T/scan.py /e/Projects/AsterianAstral/build/named2srg.tsrg dump.txt | tail -3) &
python -I - <<'E' &
import zipfile,json,glob
for f in glob.glob('E:/Projects/AsterianAstral/dist/*.jar'):
    z=zipfile.ZipFile(f); n=z.namelist(); j=[x for x in n if x.endswith('.json')]
    for x in j: json.loads(z.read(x))
    print(f[-32:],'json',len(j),'zip',z.testzip(),'bad',[x for x in n if any(b in x for b in('bettercombat','kosmx','com/tom','isxander','assets/minecraft','Test'))])
E
wait
