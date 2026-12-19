"""Generate signed content and optionally publish only update files to GitHub."""
from pathlib import Path
import argparse, base64, json, os, shutil, hashlib, subprocess, tempfile
ROOT=Path(__file__).resolve().parent
ASSETS=ROOT/'app/src/main/assets'
WEB=ASSETS/'www'
BASE=ASSETS/'base.json'
REMOTE='https://github.com/Z0rD4n0v1ch/rejar-box.git'
def compact(o):
    return json.dumps(o,sort_keys=True,ensure_ascii=False,separators=(',',':')).encode()
def info(file):
    return dict(sha256=hashlib.sha256(file.read_bytes()).hexdigest(),size=file.stat().st_size)
def make(revision,notes,min_code):
    files={}
    for path in sorted(WEB.rglob('*')):
        if not path.is_file():continue
        rel=path.relative_to(WEB).as_posix()
        if path.is_symlink() or not path.resolve().is_relative_to(WEB.resolve()) or path.suffix.lower() in {'.pem','.p12','.jks','.keystore','.key','.env'} or '..' in rel or len(rel)>220:
            raise ValueError('Unsafe path '+rel)
        if path.stat().st_size>64*1024**2:raise ValueError(rel)
        files[rel]=info(path)
    if not {'index.html','games/list.js','hub/device.js','transfer.html'}<=files.keys():raise ValueError('Missing web assets')
    if len(files)>6000 or sum(f['size'] for f in files.values())>512*1024**2:raise ValueError('Content too large')
    return dict(format=1,package='xyz.z0rdan.rejarbox',revision=revision,minCode=min_code,notes=notes,files=files)
def publish(out):
    def git(*args):
        subprocess.run(['git',*args],check=True)
    with tempfile.TemporaryDirectory() as d:
        git('clone','-q','--depth','1','-b','main',REMOTE,d)
        remote=Path(d)/'updates'
        if remote.is_symlink() or (remote/'files').is_symlink():raise ValueError('Unexpected link')
        if (remote/'channel.json').exists():
            def version(p):return json.loads(base64.b64decode(json.loads((p/'channel.json').read_bytes())['payload']))['revision']
            if version(remote)>=version(out):raise ValueError('Use a higher revision')
        for f in out.rglob('*'):
            if not f.is_file():continue
            target=remote/f.relative_to(out)
            if target.is_symlink():raise ValueError('Unexpected link')
            target.parent.mkdir(exist_ok=True,parents=True)
            shutil.copyfile(f,target)
        git('-C',d,'add','--','updates')
        git('-C',d,'commit','-m','Update Rejar Box catalog')
        git('-C',d,'push','origin','HEAD:main')
def main():
    p=argparse.ArgumentParser()
    p.add_argument('revision',type=int)
    p.add_argument('--key',type=Path,required=True)
    p.add_argument('--notes',default='')
    p.add_argument('--min-code',default=2,type=int)
    p.add_argument('--apk',type=Path)
    p.add_argument('--apk-code',type=int)
    p.add_argument('--publish',action='store_true')
    a=p.parse_args()
    base=json.loads(BASE.read_bytes())
    original=json.loads((ROOT/'original-base.json').read_bytes())
    if a.revision<1 or a.revision>2**53-1:raise ValueError('Bad revision')
    doc=make(a.revision,a.notes,a.min_code)
    out=ROOT/'releases'/str(a.revision)/'updates'
    if out.exists():raise ValueError('Output exists: '+str(out))
    if a.apk:
        if not a.apk_code or a.apk.stat().st_size>96*1024**2:raise ValueError('Invalid APK parameters')
        doc['apk']=dict(code=a.apk_code,**info(a.apk))
    payload=compact(doc)
    password=os.getenv('REJAR_KEY_PASS')
    if password is None:
        import getpass
        password=getpass.getpass('Channel.pem password: ')
    env=dict(os.environ,REJAR_KEY_PASS=password)
    def run(*cmd,data=None):
        return subprocess.run(['openssl',*cmd],input=data,stdout=subprocess.PIPE,check=True,env=env).stdout
    opts=['-passin','env:REJAR_KEY_PASS']
    if run('pkey','-in',str(a.key),*opts,'-pubout','-outform','DER')!=(ASSETS/'channel.der').read_bytes():raise ValueError('Wrong key')
    signature=run('dgst','-sha256','-sign',str(a.key),*opts,data=payload)
    envelope=compact(dict(payload=base64.b64encode(payload).decode(),signature=base64.b64encode(signature).decode()))
    if len(envelope)>2*1024**2:raise ValueError('Manifest too large')
    data=out/'files'
    data.mkdir(parents=True)
    for path,e in doc['files'].items():
        if base['files'].get(path)!=e or original['files'].get(path)!=e:shutil.copyfile(WEB/path,data/e['sha256'])
    if a.apk:shutil.copyfile(a.apk,data/(doc['apk']['sha256']+'.apk'))
    (out/'channel.json').write_bytes(envelope)
    print(out,len(list(data.iterdir())),'downloadable objects')
    if a.publish:publish(out)
if __name__=='__main__':main()
