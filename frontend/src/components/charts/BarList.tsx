// Grafico de barras horizontales sin librerias externas (div con ancho proporcional).
export interface BarItem {
  label: string;
  value: number;
  hint?: string;
}

export function BarList({ items, color = 'bg-primary' }: { items: BarItem[]; color?: string }) {
  const max = Math.max(1, ...items.map((i) => i.value));
  if (!items.length) {
    return <p className="text-muted mb-0">Sin datos en el rango seleccionado.</p>;
  }
  return (
    <div>
      {items.map((i) => (
        <div className="d-flex align-items-center mb-2" key={i.label}>
          <div className="small text-truncate" style={{ width: '38%' }} title={i.label}>
            {i.label}
          </div>
          <div className="flex-grow-1 bg-light rounded" style={{ height: 22 }}>
            <div className={`${color} rounded`} style={{ width: `${(i.value / max) * 100}%`, height: '100%' }} />
          </div>
          <div className="small ms-2 text-end" style={{ width: '24%' }}>
            {i.hint ?? i.value}
          </div>
        </div>
      ))}
    </div>
  );
}
