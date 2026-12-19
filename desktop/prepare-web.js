/* نسخ مجلد الويب جوه التطبيق قبل البيلد، عشان الـexe يبقى مستقل عن الريبو. */
const fs = require('fs');
const path = require('path');

const src = path.join(__dirname, '..', 'web');
const dst = path.join(__dirname, 'web');

fs.rmSync(dst, { recursive: true, force: true });
fs.cpSync(src, dst, { recursive: true });
console.log('copied web/ ->', dst);
