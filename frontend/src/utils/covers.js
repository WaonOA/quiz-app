/** Profile covers (the same keys are in the server's ProfileCovers.java); their colours are in style.css. */
export const COVERS = ['ocean', 'sunset', 'forest', 'grape', 'night', 'sand']

export const coverClass = (cover) => `cover-${COVERS.includes(cover) ? cover : 'default'}`
