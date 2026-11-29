import puppeteer from 'puppeteer-core';
const browser=await puppeteer.launch({executablePath:'/usr/bin/chromium',headless:true,args:[`--proxy-server=${process.env.EGRESS_PROXY}`,'--proxy-bypass-list=<-loopback>','--disable-quic']});
try{const page=await browser.newPage();await page.goto('chrome://sandbox');console.log(await page.locator('body').map(el=>el.innerText).wait());}finally{await browser.close();}
