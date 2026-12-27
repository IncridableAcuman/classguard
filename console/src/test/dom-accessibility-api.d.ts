// The package ships types its "exports" map does not point to; only the function the tests use is declared here.
declare module 'dom-accessibility-api' {
  export function computeAccessibleName(element: Element): string;
}
