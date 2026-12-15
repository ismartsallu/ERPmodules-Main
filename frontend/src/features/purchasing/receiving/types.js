export function saveBlob(blob, fileName) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(url);
}

/** Sum of the positive quantities typed on the receive grid. */
export const totalQty = q => Object.values(q).reduce((s, v) => s + (v && v > 0 ? v : 0), 0);
