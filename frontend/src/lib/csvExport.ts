export interface CsvColumn<T> {
  header: string
  value: (row: T) => string | number | boolean | null | undefined
}

function escapeCsvCell(raw: string | number | boolean | null | undefined): string {
  if (raw === null || raw === undefined) return ''
  let str = String(raw)
  // Guard against spreadsheet formula injection without corrupting numeric literals
  if (/^[=+@\t\r]/.test(str)) {
    str = `'${str}`
  }
  if (/[",\r\n]/.test(str)) {
    return `"${str.replace(/"/g, '""')}"`
  }
  return str
}

/**
 * Exports rows as a UTF-8 with BOM CSV file so Microsoft Excel opens
 * Vietnamese diacritics cleanly without garbled encoding.
 */
export function exportRowsToCsv<T>(
  filename: string,
  rows: readonly T[],
  columns: readonly CsvColumn<T>[],
): void {
  const headerLine = columns.map((col) => escapeCsvCell(col.header)).join(',')
  const bodyLines = rows.map((row) =>
    columns.map((col) => escapeCsvCell(col.value(row))).join(','),
  )
  const csvContent = `\uFEFF${[headerLine, ...bodyLines].join('\r\n')}`
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)

  const link = document.createElement('a')
  link.href = url
  link.download = filename.endsWith('.csv') ? filename : `${filename}.csv`
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
