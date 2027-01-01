//! Pure WebDAV multistatus XML parser (network I/O stays in Kotlin/OkHttp).
//! Mirrors the element handling in `webdav/WebDavClient.kt::parse`.

use quick_xml::events::Event;
use quick_xml::Reader;
use serde::Serialize;

#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct DavEntry {
    pub href: String,
    pub display_name: Option<String>,
    pub size: i64,
    pub is_directory: bool,
    pub last_modified: String,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum Capture {
    None,
    Href,
    DisplayName,
    Size,
    LastModified,
}

fn local_name(raw: &str) -> String {
    let local = match raw.split_once(':') {
        Some((_, rest)) => rest,
        None => raw,
    };
    local.to_string()
}

pub fn parse_multistatus(xml: &str) -> Result<Vec<DavEntry>, String> {
    if xml.trim().is_empty() {
        return Err("empty xml".to_string());
    }
    let mut reader = Reader::from_str(xml);
    reader.config_mut().trim_text(false);
    let mut out: Vec<DavEntry> = Vec::new();
    let mut href: Option<String> = None;
    let mut display_name: Option<String> = None;
    let mut size: i64 = 0;
    let mut is_dir = false;
    let mut last_modified = String::new();
    let mut in_response = false;
    let mut capture = Capture::None;
    let mut capture_buf = String::new();
    let mut depth: i32 = 0;

    loop {
        let event = reader.read_event().map_err(|e| e.to_string())?;
        match event {
            Event::Start(e) => {
                depth += 1;
                let local = local_name(e.name().as_ref());
                match local.as_str() {
                    "response" => {
                        in_response = true;
                        href = None;
                        display_name = None;
                        size = 0;
                        is_dir = false;
                        last_modified = String::new();
                    }
                    "collection" => is_dir = true,
                    "href" if in_response => {
                        capture = Capture::Href;
                        capture_buf.clear();
                    }
                    "displayname" if in_response => {
                        capture = Capture::DisplayName;
                        capture_buf.clear();
                    }
                    "getcontentlength" if in_response => {
                        capture = Capture::Size;
                        capture_buf.clear();
                    }
                    "getlastmodified" if in_response => {
                        capture = Capture::LastModified;
                        capture_buf.clear();
                    }
                    _ => {}
                }
            }
            Event::Empty(e) => {
                let local = local_name(e.name().as_ref());
                if local == "collection" {
                    is_dir = true;
                }
            }
            Event::Text(e) => {
                if capture != Capture::None {
                    capture_buf.push_str(&e.xml10_content());
                }
            }
            Event::CData(e) => {
                if capture != Capture::None {
                    capture_buf.push_str(&e.into_inner());
                }
            }
            Event::GeneralRef(e) => {
                if capture != Capture::None {
                    match e.resolve_char_ref() {
                        Ok(Some(c)) => capture_buf.push(c),
                        _ => match e.as_ref() {
                            "amp" => capture_buf.push('&'),
                            "lt" => capture_buf.push('<'),
                            "gt" => capture_buf.push('>'),
                            "quot" => capture_buf.push('"'),
                            "apos" => capture_buf.push('\''),
                            other => {
                                capture_buf.push('&');
                                capture_buf.push_str(other);
                                capture_buf.push(';');
                            }
                        },
                    }
                }
            }
            Event::End(e) => {
                depth -= 1;
                let local = local_name(e.name().as_ref());
                match local.as_str() {
                    "href" if capture == Capture::Href => {
                        href = Some(std::mem::take(&mut capture_buf));
                        capture = Capture::None;
                    }
                    "displayname" if capture == Capture::DisplayName => {
                        display_name = Some(std::mem::take(&mut capture_buf));
                        capture = Capture::None;
                    }
                    "getcontentlength" if capture == Capture::Size => {
                        let text = std::mem::take(&mut capture_buf);
                        size = text.trim().parse::<i64>().unwrap_or(0);
                        capture = Capture::None;
                    }
                    "getlastmodified" if capture == Capture::LastModified => {
                        last_modified = std::mem::take(&mut capture_buf);
                        capture = Capture::None;
                    }
                    "response" if in_response => {
                        in_response = false;
                        capture = Capture::None;
                        let h = href.take().unwrap_or_default().trim().to_string();
                        if !h.is_empty() {
                            out.push(DavEntry {
                                href: h,
                                display_name: display_name.take(),
                                size,
                                is_directory: is_dir,
                                last_modified: std::mem::take(&mut last_modified),
                            });
                        }
                    }
                    _ => {}
                }
            }
            Event::Eof => break,
            _ => {}
        }
    }
    if depth != 0 {
        return Err("unclosed xml element".to_string());
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_namespaced_multistatus() {
        let xml = r#"<?xml version="1.0" encoding="utf-8"?>
<d:multistatus xmlns:d="DAV:">
  <d:response>
    <d:href>/dav/Movies/</d:href>
    <d:propstat><d:prop>
      <d:displayname>电影库</d:displayname>
      <d:resourcetype><d:collection/></d:resourcetype>
      <d:getcontentlength>0</d:getcontentlength>
      <d:getlastmodified>Mon, 01 Jan 2027 00:00:00 GMT</d:getlastmodified>
    </d:prop></d:propstat>
  </d:response>
  <d:response>
    <d:href>/dav/Movies/Episode%20%231.mkv</d:href>
    <d:propstat><d:prop>
      <d:displayname>第 1 集 &amp; 预告</d:displayname>
      <d:resourcetype/>
      <d:getcontentlength> 123456 </d:getcontentlength>
      <d:getlastmodified>Tue, 02 Jan 2027 01:02:03 GMT</d:getlastmodified>
    </d:prop></d:propstat>
  </d:response>
</d:multistatus>"#;
        let entries = parse_multistatus(xml).expect("valid xml");
        assert_eq!(entries.len(), 2);
        assert_eq!(entries[0].href, "/dav/Movies/");
        assert_eq!(entries[0].display_name.as_deref(), Some("电影库"));
        assert!(entries[0].is_directory);
        assert_eq!(entries[0].size, 0);
        assert_eq!(entries[0].last_modified, "Mon, 01 Jan 2027 00:00:00 GMT");
        assert_eq!(entries[1].href, "/dav/Movies/Episode%20%231.mkv");
        assert_eq!(entries[1].display_name.as_deref(), Some("第 1 集 & 预告"));
        assert!(!entries[1].is_directory);
        assert_eq!(entries[1].size, 123456);
    }

    #[test]
    fn handles_cdata_entities_empty_and_malformed_size() {
        let xml = r#"<multistatus>
          <response><href><![CDATA[/a b/]]></href><displayname>A &lt; B</displayname><getcontentlength>bad</getcontentlength></response>
          <response><href>   </href><displayname>ignored</displayname></response>
          <response><href>/c/</href><resourcetype><collection xmlns="DAV:" /></resourcetype><getcontentlength>-1</getcontentlength></response>
        </multistatus>"#;
        let entries = parse_multistatus(xml).expect("valid xml");
        assert_eq!(entries.len(), 2);
        assert_eq!(entries[0].href, "/a b/");
        assert_eq!(entries[0].display_name.as_deref(), Some("A < B"));
        assert_eq!(entries[0].size, 0);
        assert!(!entries[0].is_directory);
        assert_eq!(entries[1].href, "/c/");
        assert!(entries[1].is_directory);
        assert_eq!(entries[1].size, -1);
    }

    #[test]
    fn empty_and_malformed_xml_behaviour() {
        assert!(parse_multistatus("<multistatus></multistatus>").unwrap().is_empty());
        assert!(parse_multistatus("").is_err());
        assert!(parse_multistatus("<multistatus><response>").is_err());
        assert!(parse_multistatus("<multistatus><response><href>/x</href></response></multistatus>").is_ok());
    }
}
