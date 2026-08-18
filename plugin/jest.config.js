/** @type {import('jest').Config} */
module.exports = {
  testMatch: [
    '<rootDir>/test/unit/**/*.test.js',
    '<rootDir>/test/property/**/*.property.test.js',
  ],
  testEnvironment: 'node',
};
