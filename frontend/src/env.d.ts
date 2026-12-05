interface ImportMetaEnv {
  /** "mock" (default) or "http". */
  readonly VITE_API_MODE?: string
  /** Backend origin for http mode; empty = same origin via the Vite /api proxy. */
  readonly VITE_API_BASE_URL?: string
}
