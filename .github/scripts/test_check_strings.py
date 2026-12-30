import tempfile
import unittest
from pathlib import Path

import check_strings as cs

RAIN = "Highest chance of rain %1$d%% at %2$s"


def problems(source, translated):
    with tempfile.TemporaryDirectory() as folder:
        for name, content in (("values", source), ("values-de", translated)):
            path = Path(folder, "app/src/main/res", name, "strings.xml")
            path.parent.mkdir(parents=True)
            path.write_text(f"<resources>{content}</resources>", encoding="utf-8")
        return [problem for _, _, problem, _ in cs.check(folder)]


def string(text, name="a"):
    return f'<string name="{name}">{text}</string>'


class CheckStrings(unittest.TestCase):
    def test_rejects_broken_placeholders(self):
        for bad in ("Regen %1$d% um %2$s", "%%1$d ila %%2$s", "Regen %1$d%%", "Regen %1$s%% um %2$s", "Regen %1$d%% um %3$s", "Regen %1$d%% um %2$s %", " "):
            self.assertEqual(len(problems(string(RAIN), string(bad))), 1, bad)

    def test_accepts_valid_translations(self):
        for good in ("Regen %1$d%% um %2$s", "%2$s civarında %%%1$d", "Regen %d%% um %s"):
            self.assertEqual(problems(string(RAIN), string(good)), [], good)

    def test_allows_plain_percent_without_arguments(self):
        self.assertEqual(problems(string("A 50% chance"), string("Eine 50 % oder 30 % Chance")), [])
        self.assertEqual(len(problems(string("Rain"), string("Regen %1$d"))), 1)

    def test_plurals(self):
        source = '<plurals name="p"><item quantity="one">%d day</item><item quantity="other">%d days</item></plurals>'
        good = '<plurals name="p"><item quantity="one">Ein Tag</item><item quantity="few">%d Tage</item><item quantity="other">%d Tage</item></plurals>'
        self.assertEqual(problems(source, good), [])
        self.assertEqual(problems(source, '<plurals name="p"><item quantity="one">%d Tag</item></plurals>'), ["Plural has no 'other' form"])

    def test_structure(self):
        self.assertEqual(problems(string("A"), string("B") + string("C")), ["Defined more than once"])
        self.assertIn("Invalid XML", problems(string("A"), "<string>")[0])
        array = '<string-array name="l"><item>A</item><item>B</item></string-array>'
        self.assertEqual(problems(array, '<string-array name="l"><item>A</item></string-array>'), ["Array length differs from the source"])

    def test_report_contains_text_safely(self):
        report = cs.report([("f.xml", "a", "Bad", "`@everyone` | <b>\nx")])
        self.assertIn("`'@everyone' \\| <b> x`", report)
        self.assertTrue(report.startswith(cs.MARKER))


if __name__ == "__main__":
    unittest.main()
