import unittest
from discover_catalogue import validate_marker, eligible_assets
class Discovery(unittest.TestCase):
    def test_opt_in(self):
        m=dict(schema=1,publish=True,id="example",name="FW Example",packageName="nz.co.fordwalls.example",status="experimental",description="Example",certificateSha256="a"*64,iconPath="art/icon.png")
        self.assertIsNotNone(validate_marker(m,"Fw-Example"))
        for override in ({"publish":False},{"status":"restricted"},{"packageName":"nz.co.fordwalls.hub"},{"certificateSha256":"bad"},{"iconPath":"../secret.png"},{"id":"driver"}):
            self.assertIsNone(validate_marker(dict(m,**override),"Fw-Example"))
        for repo in ("transport","Fw-Dispatch","Fw-hubapp","Fw-downloadable","Unrelated"):
            self.assertIsNone(validate_marker(m,repo))
        self.assertIsNone(validate_marker(None,"Fw-Example"))
    def test_shared_isolation(self):
        app={"packageName":"nz.co.fordwalls.fwfleet"}
        release={"tag_name":"fleet-v0.7-alpha","assets":[{"name":"FW-Fleet-7.apk"},{"name":"FW-Collections-21.apk"},{"name":"FW-Fleet-debug.apk"}]}
        self.assertEqual(eligible_assets("Fw-downloadable",app,release),[{"name":"FW-Fleet-7.apk"}])
        self.assertEqual(eligible_assets("Fw-downloadable",app,dict(release,tag_name="collections-updates")),[])
        self.assertEqual(eligible_assets("Fw-downloadable",{"packageName":"nz.co.fordwalls.collections"},release),[])
if __name__=="__main__":unittest.main()
