/** Translated category name, falling back to the name stored on the server. */
export function categoryLabel(
  t: (key: string) => string,
  has: (key: string) => boolean,
  code: string | null | undefined,
  name: string | null | undefined,
): string {
  if (code && has(`category.${code}`)) return t(`category.${code}`)
  return name && name.trim() ? name : t('common.noCategory')
}
