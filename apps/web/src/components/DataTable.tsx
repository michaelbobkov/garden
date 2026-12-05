import type { ReactNode } from 'react';

export interface Column<T> {
  id: string;
  name: string;
  render: (row: T) => ReactNode;
}

export interface DataTableProps<T> {
  label: string;
  rows: readonly T[];
  columns: readonly Column<T>[];
  rowKey: (row: T) => string;
  emptyMessage: string;
  onRowClick?: (row: T) => void;
}

/**
 * Minimal read-only table styled with Gravity UI tokens. The uikit legacy Table eagerly imports the
 * optional @hello-pangea/dnd peer, which this app does not need (ADR-0004).
 */
export function DataTable<T>({
  label,
  rows,
  columns,
  rowKey,
  emptyMessage,
  onRowClick,
}: DataTableProps<T>) {
  return (
    <div className="data-table">
      <table aria-label={label}>
        <thead>
          <tr>
            {columns.map((c) => (
              <th key={c.id} scope="col">
                {c.name}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.length === 0 ? (
            <tr>
              <td colSpan={columns.length} className="data-table__empty">
                {emptyMessage}
              </td>
            </tr>
          ) : (
            rows.map((row) => (
              <tr
                key={rowKey(row)}
                className={onRowClick ? 'data-table__row_clickable' : undefined}
              >
                {columns.map((c, i) => {
                  const Cell = i === 0 ? 'th' : 'td';
                  return (
                    <Cell key={c.id} scope={i === 0 ? 'row' : undefined}>
                      {i === 0 && onRowClick ? (
                        <button
                          type="button"
                          className="data-table__link"
                          onClick={() => {
                            onRowClick(row);
                          }}
                        >
                          {c.render(row)}
                        </button>
                      ) : (
                        c.render(row)
                      )}
                    </Cell>
                  );
                })}
              </tr>
            ))
          )}
        </tbody>
      </table>
    </div>
  );
}
