//! Rust port of `player/MpvCommandParser.kt`.
//! Splits an mpv command line into argv, honouring double quotes, single quotes
//! and backslash escapes (mirrors mpv's command string parsing closely enough
//! for user-authored macros).

pub fn parse(line: &str) -> Vec<String> {
    let chars: Vec<char> = line.chars().collect();
    let mut out: Vec<String> = Vec::new();
    let mut cur = String::new();
    let mut in_single = false;
    let mut in_double = false;
    let mut has_token = false;
    let mut i = 0usize;
    while i < chars.len() {
        let c = chars[i];
        if in_single {
            if c == '\'' {
                in_single = false;
            } else {
                cur.push(c);
            }
        } else if in_double {
            match c {
                '\\' => {
                    if i + 1 < chars.len() {
                        let n = chars[i + 1];
                        if n == '"' || n == '\\' || n == '$' || n == '`' {
                            cur.push(n);
                            i += 1;
                        } else {
                            cur.push(c);
                        }
                    } else {
                        cur.push(c);
                    }
                }
                '"' => in_double = false,
                _ => cur.push(c),
            }
        } else {
            match c {
                '\'' => {
                    in_single = true;
                    has_token = true;
                }
                '"' => {
                    in_double = true;
                    has_token = true;
                }
                '\\' => {
                    if i + 1 < chars.len() {
                        cur.push(chars[i + 1]);
                        i += 1;
                    } else {
                        cur.push(c);
                    }
                    has_token = true;
                }
                _ if c.is_whitespace() => {
                    if has_token || !cur.is_empty() {
                        out.push(std::mem::take(&mut cur));
                        has_token = false;
                    }
                }
                _ => {
                    cur.push(c);
                    has_token = true;
                }
            }
        }
        i += 1;
    }
    if has_token || !cur.is_empty() {
        out.push(cur);
    }
    out
}

#[cfg(test)]
mod tests {
    use super::parse;

    #[test]
    fn splits_basic_and_whitespace() {
        assert_eq!(parse("loadfile  a.mp4   replace"), vec!["loadfile", "a.mp4", "replace"]);
        assert_eq!(parse("   "), Vec::<String>::new());
        assert_eq!(parse(""), Vec::<String>::new());
    }

    #[test]
    fn quotes_and_escapes_match_kotlin_semantics() {
        assert_eq!(parse(r#"set "my title" value"#), vec!["set", "my title", "value"]);
        assert_eq!(parse(r#"set 'single quoted' x"#), vec!["set", "single quoted", "x"]);
        assert_eq!(parse(r#"a\ b c"#), vec!["a b", "c"]);
        assert_eq!(parse(r#""a\"b" "c\\d" "e\$f" "g\`h""#), vec![r#"a"b"#, r#"c\d"#, r#"e$f"#, r#"g`h"#]);
        assert_eq!(parse(r#""a\nb""#), vec![r#"a\nb"#]);
        assert_eq!(parse(r#""unterminated"#), vec!["unterminated"]);
        assert_eq!(parse(r#"'unterminated"#), vec!["unterminated"]);
    }

    #[test]
    fn empty_quoted_tokens_and_special_chars() {
        assert_eq!(parse(r#""""#), vec![""]);
        assert_eq!(parse(r#"''"#), vec![""]);
        assert_eq!(parse(r#"a "" b"#), vec!["a", "", "b"]);
        assert_eq!(parse("set 标题 中文 测试.mp4"), vec!["set", "标题", "中文", "测试.mp4"]);
        assert_eq!(parse(r#""路径 / 电影" "#), vec!["路径 / 电影"]);
        assert_eq!(parse(r#"trailing\"#), vec!["trailing\\"]);
    }
}
