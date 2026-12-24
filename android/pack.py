"""Refresh Android assets from a Rejar Box checkout. The exported Studio zip is prepacked."""
from pathlib import Path
import shutil,re,sys
base=Path(__file__).resolve().parent
src=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else base.parent
dest=base/'app/src/main/assets/www'
extras=base/'extras'
assert (src/'games/list.js').exists() and (src/'transfer.html').exists()
if dest.exists():shutil.rmtree(dest)
dest.mkdir(parents=True)
def copytree(folder):
 shutil.copytree(src/folder,dest/folder,dirs_exist_ok=True,ignore=shutil.ignore_patterns('sw.js','poses'))
for f in ['index.html','icon-192.png','icon-512.png','manifest.webmanifest','transfer.html']:
 shutil.copy2(src/f,dest/f)
copytree('hub')
for f in extras.iterdir():
 if f.name!='menu.js':shutil.copy2(f,dest/'hub'/f.name)
for folder in (src/'games').iterdir():
 if folder.is_dir() and folder.name!='template' and (folder/'index.html').is_file(): copytree('games/'+folder.name)
shutil.copy2(src/'games/list.js',dest/'games/list.js')
for file in dest.rglob('*.html'):
 s=file.read_text()
 root=file.parent==dest
 prefix='' if root else '../../'
 s=re.sub(r'<script src="(?:https://telegram.org/[^"]+|[^"]*shared/tg.js)"[^>]*></script>', '',s)
 s=re.sub(r'<link [^>]+fonts\.googleapis\.com[^>]+>', '',s)
 s=s.replace("'serviceWorker' in navigator","false")
 s=s.replace('</head>',f'<link rel="stylesheet" href="{prefix}hub/fonts.css"><script src="{prefix}hub/device.js"></script></head>')
 if file.name!='transfer.html':
  s=s.replace('</head>',f'<script defer src="{prefix}hub/save-data.js"></script></head>')
 s=s.replace('</head>',f'<script defer src="{prefix}hub/cloud.js"></script></head>')
 # The native container already handles display cutouts.
 if file.parent.name in ('shershen','petlya'):
  s=s.replace('</head>','<style>html:root{padding:0}</style></head>')
 if file==dest/'index.html':
  s=s.replace('<span id="shelfCount"></span>', '<a href="/updates" style="color:#c0fa55;text-decoration:none;font-size:14px">↻ Обновления</a><span id="shelfCount" hidden></span>')
  s=s.replace('<h3>Правила</h3>', '<p><a href="transfer.html">Перенос сохранений</a></p><h3>Правила</h3>')
  s=s.replace('«Установить» добавит Rejar Box на главный экран. После первого открытия игры работают без интернета.', 'Все игры входят в приложение. Системная кнопка «Назад» возвращает в библиотеку после подтверждения.')
  s=s.replace('<p><a href="transfer.html">','<p><a href="/updates">Обновления</a></p><p><a href="transfer.html">')
  s=s.replace('if(!navigator.onLine', 'if(false').replace('navigator.onLine ?', 'true ?')
  s=s.replace('<button class="tool" id="sound">','<a class="tool" href="transfer.html" title="Облачные сохранения" aria-label="Перенос сохранений"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M6 4v13m-4-4 4 4 4-4M18 20V7m-4 4 4-4 4 4"/></svg></a><button class="tool" id="sound">')
 if file.parent.name=='strazha':
  s=s.replace('let last=0,acc=0;', (extras/'menu.js').read_text()+'\nwindow.pauseGame=suspend;\nlet last=0,acc=0;')
  s=s.replace('update();acc-=1000/60;}draw();','update();acc-=1000/60;}draw();padCursor();')
 if file.parent.name=='petlya':
  s=s.replace('window.__petlya=',"window.pauseGame=()=>{saveGame();if(ST.scene==='play'&&!ST.modal)openPause()};\nwindow.__petlya=")
 file.write_text(s)
