"""Run with python check_launcher.py path/to/test.apk and Playwright Chromium."""
import os
import sys
from urllib.parse import urlsplit
from zipfile import ZipFile
from playwright.sync_api import sync_playwright

origin = 'https://appassets.androidplatform.net/'
with ZipFile(sys.argv[1]) as apk, sync_playwright() as pw:
    def serve(route):
        path = urlsplit(route.request.url).path.lstrip('/')
        if not path or path.endswith('/'):
            path += 'index.html'
        try:
            body = apk.read('assets/www/' + path)
        except KeyError:
            route.fulfill(status=404, body='')
            return
        import mimetypes
        mime = mimetypes.guess_type(path)[0] or 'application/octet-stream'
        route.fulfill(content_type=mime, body=body)

    browser = pw.chromium.launch(executable_path=os.getenv('CHROMIUM'))
    page = browser.new_page(viewport={'width':390,'height':844}, has_touch=True, locale='ru-RU')
    page.set_default_timeout(5000)
    errors = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.route(origin+'**',serve)
    page.goto(origin)
    assert not errors, errors
    for tab,(game,count) in enumerate([('shershen',11), ('strazha',15)]):
        page.locator('nav button').nth(tab).tap()
        links = page.locator('main a')
        assert links.count()==count, (game,links.count(),errors)
        for level in range(3):
            page.locator('section button').nth(level).tap()
            expected = [f'games/{game}/?mission={n}&diff={level}' for n in range(1,count+1)]
            assert links.evaluate_all('(links)=>links.map(a=>a.getAttribute("href"))')==expected
        for n in range(1,count+1):
            level = n%3
            page.locator('section button').nth(level).tap()
            links.nth(n-1).tap()
            page.wait_for_url(origin+f'games/{game}/?mission={n}&diff={level}')
            if tab==0:
                state = page.evaluate('[__hornet.ST.mission+1,__hornet.ST.diff,__hornet.ST.scene]')
                assert state==[n,level,'play'],state
            else:
                state = page.evaluate('[__strazha.L.mi,__strazha.SAVE.diff,__strazha.ST.scene]')
                assert state==[n,level,'game'],state
            assert not errors,errors
            page.goto(origin)
            assert links.count()==count
            print(game,n,'OK',flush=True)
    browser.close()
