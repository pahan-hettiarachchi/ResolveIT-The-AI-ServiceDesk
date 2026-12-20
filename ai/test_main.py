import unittest
from main import classify, TicketText


class ClassifierTests(unittest.TestCase):
    def test_known_example(self):
        self.assertEqual(classify(TicketText(text="wifi cannot connect"))
                         ["category"], "NETWORK")

    def test_unknown_example(self):
        self.assertEqual(classify(TicketText(text="zebra banana violin"))
                         ["category"], "OTHER")


if __name__ == "__main__":
    unittest.main()
