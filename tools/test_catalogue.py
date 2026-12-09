import unittest
from verify_catalogue import allowed, parse_apk

class CatalogueTests(unittest.TestCase):
    def test_hosts(self):
        for url in ("http://github.com/file","https://github.com.evil.test/file","https://evil@github.com/file","https://github.com:444/file","https://github.com/file#x"):
            self.assertFalse(allowed(url, {"github.com"}))
        self.assertTrue(allowed("https://github.com/file", {"github.com"}))
    def test_apk_identity(self):
        row={"versionCode":8,"versionName":"1.8","certificateSha256":"a"*64}
        good="package: name='nz.co.fordwalls.fwtimesheets' versionCode='8' versionName='1.8'\nsdkVersion:'26'"
        cert="Signer #1 certificate SHA-256 digest: "+"a"*64
        self.assertEqual(parse_apk(good,cert,row,"nz.co.fordwalls.fwtimesheets"),26)
        for info, proof in ((good.replace("'8'","'9'"),cert),(good+"\napplication-debuggable",cert),(good,cert.replace("a"*64,"b"*64)),(good,cert+"\n"+cert),(good,"")):
            with self.assertRaises(ValueError):
                parse_apk(info,proof,row,"nz.co.fordwalls.fwtimesheets")
if __name__ == "__main__":
    unittest.main()
