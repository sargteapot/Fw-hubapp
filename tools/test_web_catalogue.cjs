const fs=require('node:fs'),os=require('node:os'),path=require('node:path'),cryptoNode=require('node:crypto'),assert=require('node:assert/strict');
globalThis.crypto=cryptoNode.webcrypto;
const {verify,apkAllowed,iconAllowed}=require('../catalogue/website-apps.js');
(async()=>{
 const {privateKey,publicKey}=cryptoNode.generateKeyPairSync('ec',{namedCurve:'prime256v1'});
 const pin=publicKey.export({format:'der',type:'spki'}).toString('base64'),seq=Math.floor(Date.now()/1000);
 const raw=Buffer.from(JSON.stringify({schema:1,sequence:seq,expiresAt:seq+604800,apps:[]}));
 const envelope={payload:raw.toString('base64'),signature:cryptoNode.sign('sha256',raw,privateKey).toString('base64')};
 assert.equal((await verify(envelope,pin)).sequence,seq);
 await assert.rejects(()=>verify({...envelope,payload:Buffer.from(JSON.stringify({schema:1,sequence:seq+1,expiresAt:seq+604800,apps:[]})).toString('base64')},pin));
 assert(!apkAllowed('https://github.com.evil.test/sargteapot/Fw-Test/releases/download/v1/a.apk'));
 assert(apkAllowed('https://github.com/sargteapot/Fw-Test/releases/download/v1/a.apk'));
 assert(!iconAllowed('https://raw.githubusercontent.com/other/Fw-Test/'+'a'.repeat(40)+'/icon.png'));
 console.log('Browser signature, tamper and origin checks passed');
})().catch(e=>{console.error(e);process.exitCode=1});
