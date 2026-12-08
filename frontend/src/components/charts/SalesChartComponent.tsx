import { BarList } from './BarList';
import type { HourlySales } from '../../types/report';

// Ventas por hora (UTC).
export function SalesChartComponent({ data }: { data: HourlySales[] }) {
  return (
    <BarList
      color="bg-primary"
      items={data.map((h) => ({
        label: new Date(h.hour + 'Z').toLocaleString('es-CL', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' }),
        value: Number(h.sales),
        hint: `$${Number(h.sales).toLocaleString('es-CL')} (${h.orders})`,
      }))}
    />
  );
}
