// The recorded answers of a sample server: require('./sample.cjs')('survival').
const fs = require('fs');
const path = require('path');

const build = process.env.BUILD_DIR || path.join(__dirname, '../../build');
module.exports = server => JSON.parse(fs.readFileSync(path.join(build, 'checks/sample', `${server}.json`), 'utf8')).answers;
