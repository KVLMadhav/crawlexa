import http from 'node:http';
import lighthouse from 'lighthouse';
import * as chromeLauncher from 'chrome-launcher';
import puppeteer from 'puppeteer-core';
let busy = false;
const proxy = process.env.EGRESS_PROXY;
if (!proxy) throw new Error('A public-only egress proxy is required');
const server = http.createServer(async (req,res) => {
  const reply = (status, body) => {res.writeHead(status, {'Content-Type':'application/json'});res.end(JSON.stringify(body));};
  if (req.method === 'GET' && req.url === '/health') return reply(200,{status:'alive'});
  if (req.method !== 'POST' || req.url !== '/measure') return reply(404, {error:'Not found'});
  if (busy) return reply(429, {error:'A lab run is already active'});
  let size = 0, raw = '';
  for await (const chunk of req) { size += chunk.length; if (size > 4096) return reply(413,{error:'Too large'}); raw += chunk; }
  let url;
  try { url = new URL(JSON.parse(raw).url); if (!['http:','https:'].includes(url.protocol) || url.username || url.password || url.port) throw new Error(); }
  catch { return reply(422, {error:'Invalid public URL'}); }
  busy = true;
  let chrome, timer, browser, stage='launching sandboxed Chromium';
  const result = {url:url.href,kind:'lab',lcp_ms:null,cls:null,runs:0,profile:'Lighthouse mobile simulated throttling',tool:'Lighthouse 13.6.0',timestamp:new Date().toISOString()};
  try {
    chrome = await chromeLauncher.launch({chromeFlags:['--headless=new', `--proxy-server=${proxy}`, '--proxy-bypass-list=<-loopback>', '--disable-quic', '--disable-background-networking','--disable-component-update','--disable-sync','--no-first-run','--disable-extensions','--force-webrtc-ip-handling-policy=disable_non_proxied_udp'], handleSIGINT:false});
    stage='connecting to Chromium';
    // Sandbox stays enabled. No --no-sandbox or privileged container fallback.
    browser = await puppeteer.connect({browserURL:`http://127.0.0.1:${chrome.port}`});
    const page = await browser.newPage();
    await page.setBypassServiceWorker(true);
    await page.setRequestInterception(true);
    page.on('request',request=>{
      if(request.isNavigationRequest() && request.frame()===page.mainFrame() && request.url()!==url.href && request.url()!=='about:blank') request.abort();
      else request.continue();
    });
    const session = await page.createCDPSession();
    await session.send('Network.enable');
    let requests=0,bytes=0;
    session.on('Network.requestWillBeSent',() => { if (++requests > 180) chrome.kill(); });
    session.on('Network.dataReceived',event => { bytes += event.dataLength; if (bytes > 25*1024*1024) chrome.kill(); });
    timer = setTimeout(() => chrome.kill(),70000);
    stage='measuring the page';
    const report = await lighthouse(url.href,{port:chrome.port,onlyCategories:['performance'],output:'json',logLevel:'error',maxWaitForLoad:30000,emulatedUserAgent:'Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/156.0.0.0 Mobile Safari/537.36 SignalAudit/0.1'},undefined,page);
    if (report.lhr.runtimeError) throw new Error(report.lhr.runtimeError.code);
    const lcp = report.lhr.audits['largest-contentful-paint'].numericValue;
    const cls = report.lhr.audits['cumulative-layout-shift'].numericValue;
    if (![lcp,cls].every(Number.isFinite)) throw new Error('No numeric metrics');
    Object.assign(result,{lcp_ms:lcp,cls,runs:1,error:null,settings:report.lhr.configSettings,browser:report.lhr.environment.hostUserAgent,requests,bytes});
    return reply(200,result);
  } catch(error) { result.error = `Isolated lab failed during ${stage}: ${error.name}`;console.error(JSON.stringify({stage,type:error.name,reason:String(error.message).split('\n')[0].replace(/https?:\/\/\S+/g,'[url]').slice(0,160)}));return reply(200,result); }
  finally {clearTimeout(timer);if(browser) await Promise.resolve(browser.disconnect()).catch(()=>{});if(chrome)await Promise.resolve(chrome.kill()).catch(()=>{});busy=false;}
});
server.headersTimeout=5000;server.requestTimeout=8000;server.listen(8096,'0.0.0.0');
