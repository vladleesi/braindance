// SPDX-License-Identifier: MPL-2.0

// Stands in for the `ws` package in the bundle. Ktor's JavaScript engine imports `ws` only when it runs in Node, and
// in a browser it uses the browser's own socket, so this module is never loaded.
export default null;
