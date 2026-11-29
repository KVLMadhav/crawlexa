// Diagnostic for the isolated credential-free container. Normal TLS verification remains on.
import puppeteer from 'puppeteer-core';
const browser = await puppeteer.launch({executablePath:'/usr/bin/chromium',headless:true,args:[`--proxy-server=${process.env.EGRESS_PROXY}`,'--proxy-bypass-list=<-loopback>','--disable-quic']});
const page = await browser.newPage();
page.on('requestfailed',r=>console.log('Request failure',r.failure()?.errorText));
try{await page.goto('https://plausible.io/',{waitUntil:'domcontentloaded',timeout:20000});console.log('Title:',await page.title());}
catch(e){console.log('Navigation:',e.message.split('\n')[0]);}
console.log('Browser:',await browser.version());
await browser.close();
