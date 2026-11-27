#!/usr/bin/env python3
"""Unit tests for the runtime metadata updater."""

from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path


MODULE_PATH = Path(__file__).with_name("update_runtime_versions.py")
SPEC = importlib.util.spec_from_file_location("update_runtime_versions", MODULE_PATH)
assert SPEC and SPEC.loader
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


def builds(*versions: str, platforms: tuple[str, ...] = MODULE.PYTHON_BUILD_PLATFORMS) -> str:
    """A python-build-standalone checksum list with a build of each version for each platform."""
    return "\n".join(
        f"{'a' * 64}  cpython-{version}+20261101-{platform}-install_only_stripped.tar.gz"
        for version in versions
        for platform in platforms
    ) + f"\n{'b' * 64}  cpython-3.16.1+20261101-x86_64-unknown-linux-gnu-debug-full.tar.zst\n"


class RuntimeUpdaterTest(unittest.TestCase):
    def setUp(self) -> None:
        self.feeds = {
            "java": {"available_lts_releases": [17, 21, 25]},
            "dotnet": {
                "releases-index": [
                    {"channel-version": "9.0", "release-type": "sts", "support-phase": "active"},
                    {"channel-version": "10.0", "release-type": "lts", "support-phase": "active"},
                    {"channel-version": "11.0", "release-type": "lts", "support-phase": "active"},
                    {"channel-version": "8.0", "release-type": "lts", "support-phase": "eol"},
                ]
            },
            "python": [
                {"name": "Python 3.14.7", "is_published": True, "pre_release": False},
                {"name": "Python 3.15.0a1", "is_published": True, "pre_release": True},
                {"name": "Python 3.13.15", "is_published": True, "pre_release": False},
            ],
            "node": [
                {"version": "v24.21.0", "lts": "Krypton"},
                {"version": "v26.8.2", "lts": False},
            ],
            "python-builds": builds("3.13.15", "3.14.7", "3.15.1"),
        }

    def test_selects_latest_allowed_lanes(self) -> None:
        self.assertEqual(
            {
                "java": "25",
                "dotnet": "11",
                "python": "3.14",
                "node": "24",
                "nodeInstaller": "24.21.0",
            },
            MODULE.latest_versions(self.feeds),
        )

    def test_python_moves_to_a_new_minor_version_only_from_its_first_patch_release(self) -> None:
        self.feeds["python"].append({"name": "Python 3.15.0", "is_published": True, "pre_release": False})
        self.assertEqual("3.14", MODULE.latest_versions(self.feeds)["python"], "3.15.0 alone is not enough")

        self.feeds["python"].append({"name": "Python 3.15.1", "is_published": False, "pre_release": False})
        self.assertEqual("3.14", MODULE.latest_versions(self.feeds)["python"], "an unpublished 3.15.1 does not count")

        self.feeds["python"].append({"name": "Python 3.15.1", "is_published": True, "pre_release": False})
        self.assertEqual("3.15", MODULE.latest_versions(self.feeds)["python"], "3.15.1 is out, so the list moves to 3.15")

    def test_python_waits_until_python_build_standalone_has_built_the_version_for_every_platform(self) -> None:
        self.feeds["python"].append({"name": "Python 3.15.1", "is_published": True, "pre_release": False})
        self.feeds["python-builds"] = builds("3.13.15", "3.14.7")
        self.assertEqual("3.14", MODULE.latest_versions(self.feeds)["python"], "no 3.15 build yet")

        self.feeds["python-builds"] += builds("3.15.1", platforms=("x86_64-unknown-linux-gnu",))
        self.assertEqual("3.14", MODULE.latest_versions(self.feeds)["python"], "a 3.15 build for one platform only")

        self.feeds["python-builds"] += builds("3.15.1", platforms=("aarch64-unknown-linux-gnu",))
        self.assertEqual("3.15", MODULE.latest_versions(self.feeds)["python"], "3.15 is built for every platform")

    def test_python_without_any_build_is_an_error(self) -> None:
        self.feeds["python-builds"] = ""
        with self.assertRaises(MODULE.RuntimeFeedError):
            MODULE.latest_versions(self.feeds)

    def test_dotnet_takes_only_a_supported_lts_and_never_a_preview(self) -> None:
        self.feeds["dotnet"]["releases-index"] = [
            {"channel-version": "12.0", "release-type": "lts", "support-phase": "preview"},
            {"channel-version": "11.0", "release-type": "lts", "support-phase": "go-live"},
            {"channel-version": "10.0", "release-type": "lts", "support-phase": "maintenance"},
            {"channel-version": "8.0", "release-type": "lts", "support-phase": "eol"},
        ]
        self.assertEqual("10", MODULE.latest_versions(self.feeds)["dotnet"])

    def test_python_builds_are_read_from_the_folder_that_the_latest_release_names(self) -> None:
        asked: list[str] = []

        def fetch(url: str) -> object:
            asked.append(url)
            if url == MODULE.PYTHON_BUILDS_RELEASE_URL:
                return {"tag": "20261101", "asset_url_prefix": MODULE.PYTHON_BUILDS_DOWNLOADS + "20261101"}
            return {}

        feeds = MODULE.load_feeds(fetch, lambda url: f"sums from {url}")
        self.assertEqual(f"sums from {MODULE.PYTHON_BUILDS_DOWNLOADS}20261101/SHA256SUMS", feeds["python-builds"])

        with self.assertRaises(MODULE.RuntimeFeedError):
            MODULE.load_feeds(lambda url: {"asset_url_prefix": "https://example.com/elsewhere"}, lambda url: "")

    def test_python_with_no_patch_release_at_all_is_an_error(self) -> None:
        self.feeds["python"] = [{"name": "Python 3.15.0", "is_published": True, "pre_release": False}]
        with self.assertRaises(MODULE.RuntimeFeedError):
            MODULE.latest_versions(self.feeds)

    def test_updates_properties_and_readme(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            properties = root / "runtime-versions.properties"
            properties.write_text("java=17\ndotnet=8\npython=3.12\nnode=22\nnodeInstaller=22.18.0\n", encoding="utf-8")
            readme = root / "README.md"
            readme.write_text(
                "before\n<!-- runtime-versions:start -->\nold\n<!-- runtime-versions:end -->\nafter\n",
                encoding="utf-8",
            )

            versions = MODULE.latest_versions(self.feeds)
            self.assertTrue(MODULE.update_properties(properties, versions))
            self.assertTrue(MODULE.update_readme(readme, versions))
            self.assertFalse(MODULE.update_properties(properties, versions))
            self.assertFalse(MODULE.update_readme(readme, versions))
            self.assertIn("Java 25, .NET 11, Python 3.14, and Node.js 24", readme.read_text(encoding="utf-8"))

    def test_rejects_malformed_feed(self) -> None:
        malformed = dict(self.feeds)
        malformed["node"] = [{"version": "not-a-version", "lts": "Krypton"}]
        with self.assertRaises(MODULE.RuntimeFeedError):
            MODULE.latest_versions(malformed)


if __name__ == "__main__":
    unittest.main()
