import datetime as dt
import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('guide', ROOT / 'kodi/service.raven.channels/updater.py')
guide = importlib.util.module_from_spec(spec)
spec.loader.exec_module(guide)


class ChannelTests(unittest.TestCase):
    def test_playlist_never_keeps_file_or_private_sources(self):
        data = b'#EXTM3U\n#EXTINF:-1 tvg-id="TV.us@HD",TV\nfile:///etc/passwd\n#EXTINF:-1 tvg-id="TV.us@HD",TV\nhttp://127.0.0.1/private\n'
        with patch.object(guide.socket, 'getaddrinfo', return_value=[(0, 0, 0, '', ('127.0.0.1', 80))]):
            self.assertEqual(guide.select_streams(data, [{'id': 'TV.us@HD'}]), {})

    def test_credentials_and_control_characters_rejected(self):
        for url in ('http://user:pass@example.com/a', 'https://example.com/\n#bad', 'ftp://example.com/a'):
            self.assertFalse(guide.public_url(url))

    def test_xml_entities_rejected(self):
        with self.assertRaises(ValueError):
            guide.parse_guide(b'<!DOCTYPE tv [<!ENTITY x SYSTEM "file:///etc/passwd">]><tv/>', '1', 'TV')
        with self.assertRaises((ValueError, UnicodeError)):
            guide.parse_guide('<!DOCTYPE tv [<!ENTITY x "expanded">]><tv/>'.encode('utf-16'), '1', 'TV')

    def test_programme_match_deduplication_and_cache_preservation(self):
        profile = [{'id': 'TV.us@HD', 'name': 'TV', 'group': 'Sports', 'epg': '1'}]
        listing = b'#EXTM3U\n#EXTINF:-1 tvg-id="TV.us@HD",TV\nhttps://example.com/live.m3u8\n'
        xml = b'<tv><programme channel="1" start="20261217010000 +0000" stop="20261217020000 +0000"><title>Real show</title></programme><programme channel="2" start="20261217010000 +0000" stop="20261217020000 +0000"><title>Wrong channel</title></programme></tv>'
        def fetch(url, limit):
            return listing if url == guide.PLAYLIST else xml
        with tempfile.TemporaryDirectory() as d, patch.object(guide, 'public_url', return_value=True):
            self.assertEqual(guide.refresh(d, profile, fetch, dt.datetime(2026, 12, 17, tzinfo=dt.timezone.utc)), (1, 1))
            playlist = Path(d, 'live.m3u').read_bytes()
            old = Path(d, 'guide.xml').read_bytes()
            self.assertNotIn(b'Wrong channel', old)
            def broken(url, limit):
                return listing if url == guide.PLAYLIST else b'<tv/>'
            with self.assertRaises(ValueError):
                guide.refresh(d, profile, broken)
            self.assertEqual(Path(d, 'guide.xml').read_bytes(), old)
            self.assertEqual(Path(d, 'live.m3u').read_bytes(), playlist)

    def test_stale_guide_is_not_accepted_as_current(self):
        xml = b'<tv><programme channel="1" start="20200101000000 +0000" stop="20200101010000 +0000"><title>Old</title></programme></tv>'
        self.assertEqual(guide.parse_guide(xml, '1', 'TV'), [])

    def test_redirect_cannot_leave_metadata_origins(self):
        for url in ('http://epg.pw/a', 'https://127.0.0.1/a', 'https://epg.pw:8443/a', 'https://other.example/a'):
            with self.assertRaises(ValueError):
                guide.MetadataRedirects().redirect_request(None, None, 302, '', {}, url)


if __name__ == '__main__':
    unittest.main()
