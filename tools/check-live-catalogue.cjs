const fs=require('node:fs');
globalThis.crypto=require('node:crypto').webcrypto;
const {verify}=require('../catalogue/website-apps.js');
(async()=>{
 const data=await verify(JSON.parse(fs.readFileSync(process.argv[2],'utf8')),fs.readFileSync('catalogue/public-key.der.b64','utf8').trim());
 const hub=data.apps.find(a=>a.id==='hub');
 if(!hub||!hub.releases.length)throw Error('Hub missing');
 const driver=data.apps.find(a=>a.id==='driver');
 if(driver&&(driver.status!=='restricted'||driver.releases.length))throw Error('Driver is not restricted');
 console.log('Live catalogue signature, expiry, structure and restrictions verified: '+data.apps.map(a=>a.id).join(', '));
})().catch(e=>{console.error(e.message);process.exitCode=1});
