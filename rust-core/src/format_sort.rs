//! Rust port of the pure helpers in `util/Format.kt`:
//! time formatting, natural filename ordering and pure string path helpers.

pub fn format_time(seconds: f64) -> String {
    if seconds.is_nan() || seconds < 0.0 {
        return "00:00".to_string();
    }
    let total = if seconds.is_infinite() {
        if seconds > 0.0 { i64::MAX } else { 0 }
    } else {
        seconds.trunc() as i64
    };
    let h = total / 3600;
    let m = (total % 3600) / 60;
    let s = total % 60;
    if h > 0 {
        format!("{}:{:02}:{:02}", h, m, s)
    } else {
        format!("{:02}:{:02}", m, s)
    }
}

/// Natural ordering matching `NaturalNameComparator` for ASCII/数字片段：
/// digit runs are compared numerically (ignoring leading zeros), other runs lexicographically.
pub fn natural_compare(a: &str, b: &str) -> i32 {
    let av: Vec<char> = a.chars().collect();
    let bv: Vec<char> = b.chars().collect();
    let mut i = 0usize;
    let mut j = 0usize;
    while i < av.len() && j < bv.len() {
        let ca = av[i];
        let cb = bv[j];
        if ca.is_ascii_digit() && cb.is_ascii_digit() {
            let mut ni = i;
            while ni < av.len() && av[ni].is_ascii_digit() {
                ni += 1;
            }
            let mut nj = j;
            while nj < bv.len() && bv[nj].is_ascii_digit() {
                nj += 1;
            }
            let na: String = av[i..ni].iter().collect::<String>().trim_start_matches('0').to_string();
            let nb: String = bv[j..nj].iter().collect::<String>().trim_start_matches('0').to_string();
            let cmp = if na.len() != nb.len() {
                (na.len() as i32) - (nb.len() as i32)
            } else {
                match na.cmp(&nb) {
                    std::cmp::Ordering::Less => -1,
                    std::cmp::Ordering::Equal => 0,
                    std::cmp::Ordering::Greater => 1,
                }
            };
            if cmp != 0 {
                return cmp;
            }
            i = ni;
            j = nj;
        } else {
            let mut ni = i;
            while ni < av.len() && !av[ni].is_ascii_digit() {
                ni += 1;
            }
            let mut nj = j;
            while nj < bv.len() && !bv[nj].is_ascii_digit() {
                nj += 1;
            }
            let sa: String = av[i..ni].iter().collect::<String>().to_lowercase();
            let sb: String = bv[j..nj].iter().collect::<String>().to_lowercase();
            let cmp = match sa.cmp(&sb) {
                std::cmp::Ordering::Less => -1,
                std::cmp::Ordering::Equal => 0,
                std::cmp::Ordering::Greater => 1,
            };
            if cmp != 0 {
                return cmp;
            }
            i = ni;
            j = nj;
        }
    }
    (av.len() - i) as i32 - (bv.len() - j) as i32
}

/// Pure string path normalization: trims surrounding whitespace, unifies `\` to `/`,
/// collapses repeated separators, drops trailing slash except for root `/`.
pub fn normalize_path(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    let absolute = trimmed.starts_with('/') || trimmed.starts_with('\\');
    let replaced = trimmed.replace('\\', "/");
    let parts: Vec<&str> = replaced.split('/').filter(|s| !s.is_empty()).collect();
    if absolute {
        if parts.is_empty() {
            "/".to_string()
        } else {
            format!("/{}", parts.join("/"))
        }
    } else {
        parts.join("/")
    }
}

/// Parent directory of a normalized path (matches Kotlin
/// `path.trimEnd('/').substringBeforeLast('/', "")` for normal slash paths).
pub fn parent_path(raw: &str) -> String {
    let normalized = normalize_path(raw);
    let trimmed = normalized.trim_end_matches('/');
    match trimmed.rfind('/') {
        Some(0) => String::new(),
        Some(idx) => trimmed[..idx].to_string(),
        None => String::new(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn format_time_common_and_edge_values() {
        assert_eq!(format_time(0.0), "00:00");
        assert_eq!(format_time(-1.0), "00:00");
        assert_eq!(format_time(f64::NAN), "00:00");
        assert_eq!(format_time(59.999), "00:59");
        assert_eq!(format_time(60.0), "01:00");
        assert_eq!(format_time(3599.9), "59:59");
        assert_eq!(format_time(3600.0), "1:00:00");
        assert_eq!(format_time(3723.5), "1:02:03");
    }

    #[test]
    fn natural_compare_numeric_edges_and_case() {
        assert!(natural_compare("ep2", "ep10") < 0);
        assert_eq!(natural_compare("ep02", "ep2"), 0);
        assert!(natural_compare("Ep2", "ep10") < 0);
        assert!(natural_compare("a", "ab") < 0);
        assert!(natural_compare("a10b", "a10c") < 0);
        assert_eq!(natural_compare("", ""), 0);
        assert!(natural_compare("", "a") < 0);
        assert!(natural_compare("01", "1") == 0);
        assert!(natural_compare("abc", "ABC") == 0);
    }

    #[test]
    fn natural_compare_unicode_and_special_chars() {
        assert!(natural_compare("第2集", "第10集") < 0);
        assert_eq!(natural_compare("电影 2", "电影 2"), 0);
        assert!(natural_compare("a-b", "a_c") < 0);
        assert!(natural_compare("special 2!", "special 10!") < 0);
    }

    #[test]
    fn normalize_and_parent_path_cases() {
        assert_eq!(normalize_path(""), "");
        assert_eq!(normalize_path("   "), "");
        assert_eq!(normalize_path("/"), "/");
        assert_eq!(normalize_path("///"), "/");
        assert_eq!(normalize_path("/a//b/"), "/a/b");
        assert_eq!(normalize_path(r"a\b\c"), "a/b/c");
        assert_eq!(normalize_path(" /电影//动作/ "), "/电影/动作");
        assert_eq!(parent_path("/storage/emulated/0/Movies/a.mp4"), "/storage/emulated/0/Movies");
        assert_eq!(parent_path("/storage/emulated/0/Movies/"), "/storage/emulated/0");
        assert_eq!(parent_path("/a"), "");
        assert_eq!(parent_path("a/b"), "a");
        assert_eq!(parent_path("single"), "");
        assert_eq!(parent_path(""), "");
        assert_eq!(parent_path("/电影/动作/影片.mkv"), "/电影/动作");
    }
}
