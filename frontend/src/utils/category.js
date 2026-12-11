/** Translated category name, falling back to the name stored on the server. */
export function categoryLabel(t, has, code, name) {
  if (code && has(`category.${code}`)) return t(`category.${code}`)
  return name && name.trim() ? name : t('common.noCategory')
}
