'use strict';
const fs=require('node:fs'),assert=require('node:assert/strict');
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const java=fs.readFileSync('app/src/main/java/com/linguax/app/MainActivity.java','utf8');
const manifest=fs.readFileSync('app/src/main/AndroidManifest.xml','utf8');
const csp=html.match(/http-equiv="Content-Security-Policy" content="([^"]+)"/i)?.[1];
assert(csp,'missing asset policy');
for(const directive of ["default-src 'none'","connect-src 'none'","object-src 'none'","frame-src 'none'","base-uri 'none'","form-action 'none'"])
  assert(csp.split(';').map(s=>s.trim()).includes(directive),'missing '+directive);
for(const guard of ['setAllowFileAccess(false)','setAllowFileAccessFromFileURLs(false)','setAllowUniversalAccessFromFileURLs(false)',
                    'setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW)','setBlockNetworkLoads(true)',
                    'setSupportMultipleWindows(false)','setJavaScriptCanOpenWindowsAutomatically(false)'])
  assert(java.includes(guard),'missing '+guard);
assert(java.includes('!"file:///android_asset/index.html".equals(r.getUrl().toString())'),'WebView no longer pins navigations to the bundled page; re-audit the origin.');
assert(manifest.includes('android:usesCleartextTraffic="false"'),'cleartext disabled');
assert(manifest.includes('android:allowBackup="false"'),'platform backup remains disabled');
assert(!/<script\s+[^>]*src\s*=/i.test(html),'app unexpectedly loads a script by URL');
console.log('PASS: bundled offline WebView boundary checked. JavaScript lint advisory remains explicit.');
