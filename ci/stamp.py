# Sajo TV: puts this build's version number and creation date into the launcher.
# usage: python3 ci/stamp.py <code> <unix-seconds>   (both jobs pass the same values)
import io, re, sys, datetime
from zoneinfo import ZoneInfo

code, at = int(sys.argv[1]), int(sys.argv[2])
t = datetime.datetime.fromtimestamp(at, ZoneInfo("Africa/Cairo"))
AR = str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩")
ar = lambda x: str(x).translate(AR)
DAYS = ["الاتنين", "التلات", "الأربع", "الخميس", "الجمعة", "السبت", "الحد"]
MONTHS = ["يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"]
h12 = t.hour % 12 or 12
n = ar(code)
date = ar("%02d-%02d-%d" % (t.day, t.month, t.year))
created = "%s %s %s %s – %s:%s %s" % (DAYS[t.weekday()], ar(t.day), MONTHS[t.month - 1], ar(t.year),
                                       ar(h12), ar("%02d" % t.minute), "ص" if t.hour < 12 else "م")

p = "web/index.html"
s = io.open(p, encoding="utf-8").read()
line = "const VERSION={n:'%s',date:'%s',created:'%s'};" % (n, date, created)
s, k = re.subn(r"const VERSION=\{[^}]*\};", lambda m: line, s)
if k != 1:
    sys.exit("stamp: expected one VERSION line in web/index.html, found %d" % k)
if "sajo-all.js" not in s and "</body>" in s:
    s = s.replace("</body>", '<script src="sajo-all.js"></script>\n</body>', 1)
io.open(p, "w", encoding="utf-8").write(s)
io.open("web/version.json", "w", encoding="utf-8").write(
    '{"code": %d, "name": "%s · %s", "created": "%s"}\n' % (code, n, date, created))
print(line)
