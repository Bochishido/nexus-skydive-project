import asyncio, json, zipfile
from pathlib import Path
from playwright.async_api import async_playwright

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'qa/v023'
OUT.mkdir(parents=True, exist_ok=True)

async def main():
    fixture = OUT / 'sample_project.zip'
    with zipfile.ZipFile(fixture, 'w', compression=zipfile.ZIP_DEFLATED) as z:
        z.writestr('sample-project/README.md', '# NEXUS import test\nThis project tests local ZIP import, review and safe Ask context.')
        z.writestr('sample-project/src/main.js', 'export function answer(){ return 42; }\n')
        z.writestr('sample-project/.env', 'SECRET_TOKEN=must-not-enter-ask-context\n')
        z.writestr('sample-project/assets/data.bin', b'\x00\x01\x02binary-data')

    async with async_playwright() as p:
        browser = await p.chromium.launch(headless=True, executable_path='/usr/bin/chromium', args=['--no-sandbox','--disable-dev-shm-usage'])
        context = await browser.new_context(viewport={'width':390,'height':844}, accept_downloads=True)
        page = await context.new_page()
        page_errors, console_errors, requests = [], [], []
        page.on('pageerror', lambda exc: page_errors.append(str(exc)))
        page.on('console', lambda msg: console_errors.append(msg.text) if msg.type == 'error' else None)
        page.on('request', lambda req: requests.append(req.url))
        html = (ROOT / 'index.html').read_text(encoding='utf-8')
        import base64
        hero = base64.b64encode((ROOT / 'assets/nexus-hero.webp').read_bytes()).decode('ascii')
        html = html.replace("url('./assets/nexus-hero.webp')", f"url('data:image/webp;base64,{hero}')")
        fake_browser_storage = r'''(() => {
          const values = new Map();
          const proto = {getItem(k){return values.has(String(k))?values.get(String(k)):null},setItem(k,v){values.set(String(k),String(v))},removeItem(k){values.delete(String(k))},clear(){values.clear()},key(i){return [...values.keys()][i]??null},get length(){return values.size}};
          Object.defineProperty(window,'localStorage',{configurable:true,value:Object.create(proto)});
          const databases = new Map();
          function createDatabase(name){
            const stores=new Map();
            const db={objectStoreNames:{contains:key=>stores.has(key)},createObjectStore(storeName,options={}){const store={keyPath:options.keyPath||'id',records:new Map(),indexes:new Set()};stores.set(storeName,store);return{createIndex:indexName=>store.indexes.add(indexName)}},
              transaction(storeNames){const tx={error:null,oncomplete:null,onabort:null,onerror:null};let completionScheduled=false;
                const scheduleComplete=()=>{if(completionScheduled)return;completionScheduled=true;setTimeout(()=>tx.oncomplete?.(),0)};
                const makeRequest=fn=>{const request={result:undefined,error:null,onsuccess:null,onerror:null};setTimeout(()=>{try{request.result=fn();request.onsuccess?.({target:request})}catch(error){request.error=error;request.onerror?.({target:request});tx.error=error;tx.onerror?.();tx.onabort?.()}},0);scheduleComplete();return request};
                tx.objectStore=storeName=>{const store=stores.get(storeName);if(!store)throw new Error('MISSING_STORE');const keyFor=value=>value?.[store.keyPath];return{
                  add(value){return makeRequest(()=>{const key=keyFor(value);if(store.records.has(key))throw new Error('DUPLICATE_KEY');store.records.set(key,value);return key})},
                  put(value){return makeRequest(()=>{const key=keyFor(value);store.records.set(key,value);return key})},
                  get(key){return makeRequest(()=>store.records.get(key))},getAll(){return makeRequest(()=>[...store.records.values()])},getAllKeys(){return makeRequest(()=>[...store.records.keys()])},delete(key){return makeRequest(()=>store.records.delete(key))},
                  index(indexName){if(!store.indexes.has(indexName))throw new Error('MISSING_INDEX');return{getAll(value){return makeRequest(()=>[...store.records.values()].filter(record=>record.importId===value))},getAllKeys(value){return makeRequest(()=>[...store.records.entries()].filter(([,record])=>record.importId===value).map(([key])=>key))}}}
                }};return tx},close(){}};return db;
          }
          Object.defineProperty(window,'indexedDB',{configurable:true,value:{open(name){const request={result:null,error:null,onupgradeneeded:null,onsuccess:null,onerror:null,onblocked:null};setTimeout(()=>{let db=databases.get(name);const fresh=!db;if(!db){db=createDatabase(name);databases.set(name,db)}request.result=db;if(fresh)request.onupgradeneeded?.({target:request});request.onsuccess?.({target:request})},0);return request}}});
        })();'''
        html = html.replace('</head>', '<script>'+fake_browser_storage+'</script></head>', 1)
        await page.set_content(html, wait_until='domcontentloaded')
        await page.wait_for_timeout(800)
        assert await page.title(), 'App should have a document title'
        status = await page.locator('#projectLibraryStatus').inner_text()
        init_msg = await page.locator('#projectImportStatus').inner_text()
        assert 'UNAVAILABLE' not in status, f'Project storage failed to initialize: {status} / {init_msg} / {page_errors} / {console_errors}'

        await page.locator('[data-tab="advanced"]').click()
        await page.locator('[data-advanced-tab="files"]').click()
        await page.wait_for_timeout(300)
        await page.locator('#projectZipInput').set_input_files(str(fixture))
        await page.wait_for_timeout(1000)
        preview = await page.locator('#projectImportPreview').inner_text()
        assert '4' in preview and 'README.md' in preview, preview
        await page.screenshot(path=str(OUT / 'project-files-preview-mobile-390x844.png'), full_page=True)
        await page.locator('#commitProjectImport').click()
        await page.wait_for_function("document.getElementById('projectImportCount').textContent.includes('1 project')")
        await page.wait_for_timeout(300)
        library_text = await page.locator('#projectImportLibrary').inner_text()
        await page.locator('.project-import-card > summary').click()
        await page.wait_for_timeout(100)
        library_text = await page.locator('#projectImportLibrary').inner_text()
        assert 'sample_project' in library_text or 'sample-project' in library_text, library_text
        assert 'README.md' in library_text and 'main.js' in library_text and '.env' in library_text

        env_row = page.locator('.project-file-row').filter(has_text='.env')
        assert await env_row.count() == 1
        assert await env_row.locator('input[type=checkbox]').count() == 0
        readme_row = page.locator('.project-file-row').filter(has_text='README.md')
        assert await readme_row.locator('input[type=checkbox]').count() == 1
        await readme_row.locator('input[type=checkbox]').check()
        await page.locator('#addSelectedProjectTextToAsk').click()
        await page.wait_for_function("document.getElementById('panel-live-lab').classList.contains('active')")
        ask_context = await page.locator('#liveContext').input_value()
        assert 'NEXUS import test' in ask_context
        assert '.env' not in ask_context and 'must-not-enter-ask-context' not in ask_context

        await page.locator('[data-tab="advanced"]').click()
        await page.locator('[data-advanced-tab="files"]').click()
        card = page.locator('.project-import-card')
        assert await card.count() == 1
        async with page.expect_download() as download_info:
            await card.get_by_role('button', name='Download project ZIP').click()
        download = await download_info.value
        export_path = OUT / 'reexported_project.zip'
        await download.save_as(export_path)
        with zipfile.ZipFile(export_path) as z:
            names = z.namelist()
            assert any(name.endswith('README.md') for name in names)
            assert any(name.endswith('main.js') for name in names)
            assert any(name.endswith('.env') for name in names)

        await page.screenshot(path=str(OUT / 'project-files-library-mobile-390x844.png'), full_page=True)

        page.once('dialog', lambda dialog: asyncio.create_task(dialog.accept()))
        await page.locator('#projectImportLibrary').get_by_role('button', name='Remove project').click()
        await page.wait_for_function("document.getElementById('projectImportCount').textContent.includes('0 projects')")

        viewports=[]
        for width,height in [(360,800),(390,844),(412,915),(768,1024),(1440,900)]:
            await page.set_viewport_size({'width':width,'height':height})
            await page.wait_for_timeout(60)
            dims=await page.evaluate("() => ({document:document.documentElement.scrollWidth,body:document.body.scrollWidth,viewport:innerWidth})")
            assert dims['document'] <= width+1 and dims['body'] <= width+1, f'Overflow at {width}x{height}: {dims}'
            viewports.append({'viewport':f'{width}x{height}','dimensions':dims,'horizontalOverflow':False})

        assert not page_errors, page_errors
        assert not console_errors, console_errors
        assert not any('/api/' in url for url in requests), requests
        result={
          'status':'PASS',
          'storage':'Test-only in-memory IndexedDB adapter; true-origin persistence is covered by the unit-level storage tests, but the browser host blocks file:// and loopback navigation.',
          'zipImportPreview':'PASS',
          'saveToLocalProjectLibrary':'PASS',
          'secretLikeFileExcludedFromAskSelection':'PASS',
          'explicitTextSelectionInsertedIntoAskWithoutSending':'PASS',
          'projectZipReexport':'PASS',
          'indexedDbPersistenceAcrossReload':'NOT CLAIMED — test harness uses in-memory storage because browser navigation to file:// and loopback is blocked.',
          'explicitDeleteConfirmation':'PASS',
          'responsiveViewports':viewports,
          'browserErrors':{'page':page_errors,'console':console_errors},
          'apiCallsDuringImport':'NONE',
          'limits':'This browser host blocks file:// and loopback navigation. UI workflow uses an in-memory IndexedDB adapter; persistence is tested separately with the project store fake, not a real HTTPS browser origin. No HONOR device was tested.'
        }
        (OUT/'browser-project-import.json').write_text(json.dumps(result,indent=2),encoding='utf-8')
        print(json.dumps(result,indent=2))
        await browser.close()

asyncio.run(main())
