import { BarList } from './BarList';
import type { TopProduct } from '../../types/report';

export function TopProductsChartComponent({ data }: { data: TopProduct[] }) {
  return (
    <BarList
      color="bg-warning"
      items={data.map((p) => ({ label: p.productName, value: p.units, hint: `${p.units} uds` }))}
    />
  );
}
