import { BarList } from './BarList';
import type { LeadTimePoint } from '../../types/report';

// Lead time = minutos entre crear el pedido y entregarlo (ultimos pedidos entregados).
export function LeadTimeChartComponent({ data }: { data: LeadTimePoint[] }) {
  return (
    <BarList
      color="bg-success"
      items={data.map((p) => ({ label: `Pedido #${p.orderId}`, value: p.minutes, hint: `${p.minutes} min` }))}
    />
  );
}
