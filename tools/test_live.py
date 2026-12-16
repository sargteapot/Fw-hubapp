import unittest
from verify_live import readback

class PublicationTests(unittest.TestCase):
    artifact={"payload":"e30=", "signature":"expected"}

    def test_old_or_changed_signature_never_passes(self):
        with self.assertRaises(RuntimeError):
            readback(self.artifact,lambda:dict(self.artifact,signature="old"),lambda t:None)
    def test_delayed_response(self):
        attempts=iter([None,{},self.artifact])
        waits=[]
        self.assertEqual(readback(self.artifact,lambda:next(attempts),waits.append),{})
        self.assertEqual(waits,[0,10,30])

if __name__=="__main__":
    unittest.main()
