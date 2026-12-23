import json
import tempfile
import unittest
from pathlib import Path

import scene_contributions as sc

COLOMBO = {"id": "colombo", "name": "Colombo", "latitude": 6.9271, "longitude": 79.8612, "radiusKm": 25}


def body(at, place="Kandy"):
    return f"### Place\n\n{place}\n\n### Country\n\nSri Lanka\n\n### Coordinates\n\n{at}\n\n### Photos\n\n_No response_\n"


class SceneContributions(unittest.TestCase):
    def test_reads_coordinates(self):
        self.assertEqual(sc.coordinates(body("7.2906, 80.6337")), (7.2906, 80.6337))
        self.assertEqual(sc.coordinates(body("-33.86 151.2").replace("\n", "\r\n")), (-33.86, 151.2))
        for bad in ("Kandy", "97.1, 80.6", "7.29", "7.29, 80.63 $(id)", "_No response_"):
            self.assertIsNone(sc.coordinates(body(bad)), bad)

    def test_flags_covered_places_and_duplicates(self):
        issue = {"body": body("6.93, 79.86")}
        comment = sc.review(issue, [COLOMBO], [{"number": 12, "body": body("6.95, 79.87")}, {"number": 13, "body": body("51.5, 0")}])
        self.assertIn("Colombo scene", comment)
        self.assertIn("#12", comment)
        self.assertNotIn("#13", comment)

    def test_never_repeats_issue_text(self):
        comment = sc.review({"body": body("nope @everyone", place="@someone <b>")}, [COLOMBO], [])
        self.assertNotIn("@", comment)
        self.assertNotIn("<b>", comment)

    def test_ignores_other_issues(self):
        self.assertFalse(sc.is_contribution({"body": None}))
        self.assertFalse(sc.is_contribution({"body": "It crashes"}))
        self.assertTrue(sc.is_contribution({"body": body("1, 2")}))

    def test_only_live_scenes_finish_issues(self):
        with tempfile.TemporaryDirectory() as folder:
            for name, info in {"kandy": {"name": "Kandy", "issue": 90}, "galle": {"name": "Galle", "issue": 91}, "paris": {"name": "Paris"}}.items():
                (Path(folder) / name).mkdir()
                (Path(folder) / name / "info.json").write_text(json.dumps(info))
            self.assertEqual(sc.finished(folder, {"kandy", "paris"}), {90: ["Kandy"]})


if __name__ == "__main__":
    unittest.main()
