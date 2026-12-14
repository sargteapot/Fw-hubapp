import unittest
from discover_catalogue import validate_marker, eligible_assets, categories
class Discovery(unittest.TestCase):
    def test_opt_in(self):
        m=dict(schema=1,publish=True,id="example",name="FW Example",packageName="nz.co.fordwalls.example",status="experimental",description="Example",certificateSha256="a"*64,iconPath="art/icon.png")
        self.assertIsNotNone(validate_marker(m,"Fw-Example"))
        for override in ({"publish":False},{"status":"restricted"},{"packageName":"nz.co.fordwalls.hub"},{"certificateSha256":"bad"},{"iconPath":"../secret.png"},{"id":"driver"}):
            self.assertIsNone(validate_marker(dict(m,**override),"Fw-Example"))
        for repo in ("transport","Fw-Dispatch","Fw-hubapp","Fw-downloadable","Unrelated"):
            self.assertIsNone(validate_marker(m,repo))
        self.assertIsNone(validate_marker(None,"Fw-Example"))
    def test_categories(self):
        self.assertEqual(categories(["work","trackers","work"]),["work","trackers"])
        self.assertEqual(categories(None),["other"])
        self.assertEqual(categories(["all","Bad","<script>",7]),["other"])
        self.assertEqual(categories(["fun","new-tools"]),["fun","new-tools"])
    def test_shared_isolation(self):
        app={"id":"fleet","packageName":"nz.co.fordwalls.fwfleet","status":"experimental"}
        baseline=dict(id="fleet",repo="Fw-downloadable",tag="fleet-v0.7-alpha",asset="FW-Fleet-7.apk",versionCode=7,versionName="0.7-alpha")
        release={"tag_name":"fleet-v0.12-alpha","assets":[{"name":"FW-Fleet-12.apk"},{"name":"FW-Collections-21.apk"},{"name":"FW-Fleet-debug.apk"}]}
        self.assertEqual(eligible_assets("Fw-downloadable",app,release,baseline),[{"name":"FW-Fleet-12.apk"}])
        self.assertEqual(eligible_assets("Fw-downloadable",app,dict(release,tag_name="collections-updates"),baseline),[])
        self.assertEqual(eligible_assets("Fw-downloadable",app,release),[])
        self.assertEqual(eligible_assets("Fw-downloadable",dict(app,id="other"),release,baseline),[])
        example=dict(id="example",packageName="nz.co.fordwalls.example",status="public")
        b=dict(id="example",repo="Fw-downloadable",tag="example-v1.0",asset="FW-Example-1.apk",versionCode=1,versionName="1.0")
        self.assertEqual(eligible_assets("Fw-downloadable",example,dict(tag_name="example-v1.1",assets=[{"name":"FW-Example-2.apk"},{"name":"FW-Fleet-2.apk"}]),b),[{"name":"FW-Example-2.apk"}])
        self.assertEqual(eligible_assets("Fw-downloadable",dict(example,status="restricted"),dict(tag_name="example-v1.1",assets=[{"name":"FW-Example-2.apk"}]),b),[])
if __name__=="__main__":unittest.main()
