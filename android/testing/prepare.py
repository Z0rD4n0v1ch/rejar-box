"""Generate an offline, independent Android test project from the packed catalog."""
from pathlib import Path
import shutil,re,sys,json
src=Path(__file__).resolve().parents[1]
dst=Path(sys.argv[1]).resolve()
dst.mkdir(parents=True,exist_ok=False)
for f in ('build.gradle','settings.gradle','gradlew','gradlew.bat','app/build.gradle'):
    (dst/f).parent.mkdir(exist_ok=True)
    shutil.copy2(src/f,dst/f)
shutil.copytree(src/'gradle',dst/'gradle')
main=dst/'app/src/main'
shutil.copytree(src/'app/src/main',main)
def edit(file,*pairs):
    text=file.read_text()
    for old,new in pairs:
        assert old in text,old
        text=text.replace(old,new)
    file.write_text(text)
testid='xyz.z0rdan.rejarbox.test'
edition=json.loads((main/'assets/base.json').read_text())['revision']
# Test-only launcher hotfix in catalog 13. Keep subsequent versions increasing.
build=edition+1
gradle=dst/'app/build.gradle'
text=gradle.read_text()
text=text[:text.index("    if (System.getenv")] +text[text.index('    compileOptions'):]
text=text.replace("applicationId 'xyz.z0rdan.rejarbox'",f"applicationId '{testid}'")
text=re.sub(r'versionCode \d+',f'versionCode {build}',text)
gradle.write_text(re.sub(r"versionName '[^']+'",f"versionName 'test.{build}'",text))
manifest=main/'AndroidManifest.xml'
s=manifest.read_text().replace('android:label="Rejar Box"','android:label="Rejar Box Test"')
s=re.sub(r'    <provider.*?/>\n','',s,flags=re.S)
s=re.sub(r'    <uses-permission [^\n]+(?:INTERNET|ACCESS_NETWORK_STATE|REQUEST_INSTALL_PACKAGES)"/>\n','',s)
manifest.write_text(s.replace('".MainActivity"','"xyz.z0rdan.rejarbox.MainActivity"'))
java=main/'java/xyz/z0rdan/rejarbox'
for f in ['Channel.kt','ApkProvider.kt']:(java/f).unlink()
for f in ['channel.der','base.json']:(main/'assets'/f).unlink()
activity=java/'MainActivity.kt'
s=activity.read_text()
def replace_section(start,end,replacement=''):
    global s
    a=s.index(start)
    s=s[:a]+replacement+s[s.index(end,a):]
replace_section('    private lateinit var channel','    private val buttons')
replace_section('                if(u.path=="/updates")','                if(u.path=="/export"')
replace_section('                if(url==HOME','            }\n        }\n        channel=Channel')
replace_section('        channel=Channel','    private fun js','        web.loadUrl(HOME)\n    }\n')
s=s.replace('channel.open(path){assets.open("www/$it")}','assets.open("www/$path")')
s=s.replace('text="REJAR BOX"','text="REJAR BOX TEST"').replace('Вернуться в библиотеку?', 'К выбору миссии?')
activity.write_text(s)
www=main/'assets/www'
home=www/'index.html'
library=www/'library.html'
home.rename(library)
edit(library,('href="/updates"','href="./"'),('↻ Обновления','Выбор миссии'),('>Обновления<','>Выбор миссии<'))
hornet=www/'games/shershen/index.html'
watch=www/'games/strazha/index.html'
h=re.findall(r"tl\('([^']+)'\)",hornet.read_text().split('const NAMES=[')[1].split('];')[0])
w=re.findall(r"n:(\d+),name:'([^']+)'",watch.read_text().split('const MISSIONS=[')[1].split('/*')[0])
assert len(h)==11 and [int(n) for n,_ in w]==list(range(1,16))
edit(hornet,("const NMIS=11;","const NMIS=11; ST.unlocked=NMIS-1;"),
     ("window.__hornet={","""const params=new URLSearchParams(location.search);
const testMission=Number(params.get('mission'));
if(Number.isInteger(testMission)&&testMission>=1&&testMission<=NMIS){
  ST.mission=testMission-1;
  if(['0','1','2'].includes(params.get('diff')))setDiff(Number(params.get('diff')));
  startMission();
}
window.__hornet={"""))
edit(watch,("any?'КАРТА МИССИЙ':'НАЧАТЬ ИГРУ'","'КАРТА МИССИЙ'"),
     ('if(any)mapOpen();else playMission(1);','mapOpen();'),
     ('function sideOpen(s){return !!SAVE.m[s.need];}', 'function sideOpen(s){return true;}'),
     ('window.__strazha={',"""const params=new URLSearchParams(location.search);
const testMission=Number(params.get('mission'));
if(Number.isInteger(testMission)&&testMission>=1&&testMission<=MISSIONS.length){
  if(['0','1','2'].includes(params.get('diff')))SAVE.diff=Number(params.get('diff'));
  startMission(testMission);
}
window.__strazha={"""))
home.write_text(Path(__file__).with_name('launcher.html').read_text()
    .replace('CATALOG_ID',str(edition)).replace('TEST_BUILD',str(build))
    .replace('GAME_TITLES',json.dumps([[v.capitalize() for v in h],[v for _,v in w]],ensure_ascii=False)))
