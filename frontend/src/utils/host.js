/** Is the site opened by a name that means "this computer"? Other devices cannot follow such a link. */
export const isLocalHost = (hostname) => ['localhost', '127.0.0.1', '[::1]'].includes(hostname)
