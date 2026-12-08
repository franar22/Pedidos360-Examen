import { useCallback, useEffect, useState } from 'react';
import { getKpis, getTopProducts } from '../services/reportService';
import type { Kpis, TopProduct } from '../types/report';
import { SalesChartComponent } from '../components/charts/SalesChartComponent';
import { LeadTimeChartComponent } from '../components/charts/LeadTimeChartComponent';
import { TopProductsChartComponent } from '../components/charts/TopProductsChartComponent';

const RANGES = [
  { value: 'last24h', label: 'Ultimas 24 horas' },
  { value: 'last7d', label: 'Ultimos 7 dias' },
  { value: 'last30d', label: 'Ultimos 30 dias' },
];

// Panel de KPIs en cuasi tiempo real: los datos llegan por Kafka a report-service (no bloquean el core de pedidos).
export function ReportsPage() {
  const [range, setRange] = useState('last24h');
  const [kpis, setKpis] = useState<Kpis | null>(null);
  const [top, setTop] = useState<TopProduct[]>([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const [k, t] = await Promise.all([getKpis(range), getTopProducts(range, 5)]);
      setKpis(k);
      setTop(t);
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [range]);

  useEffect(() => {
    void load();
    const timer = setInterval(() => void load(), 15000); // refresco automatico cada 15 s
    return () => clearInterval(timer);
  }, [load]);

  return (
    <div className="mt-4">
      <div className="d-flex justify-content-between align-items-center mb-3">
        <h2 className="mb-0">Reporteria y KPIs</h2>
        <div className="d-flex gap-2">
          <select className="form-select" value={range} onChange={(e) => setRange(e.target.value)}>
            {RANGES.map((r) => (
              <option key={r.value} value={r.value}>
                {r.label}
              </option>
            ))}
          </select>
          <button className="btn btn-outline-primary" onClick={() => void load()} disabled={loading}>
            Actualizar
          </button>
        </div>
      </div>

      {error && <div className="alert alert-danger">{error}</div>}

      {kpis && (
        <>
          <div className="row g-3 mb-4">
            <Kpi title="Pedidos" value={String(kpis.totalOrders)} />
            <Kpi title="Pedidos activos" value={String(kpis.activeOrders)} />
            <Kpi title="Ventas" value={`$${Number(kpis.totalSales).toLocaleString('es-CL')}`} />
            <Kpi
              title="Lead time promedio"
              value={kpis.averageLeadTimeMinutes == null ? '-' : `${kpis.averageLeadTimeMinutes} min`}
            />
          </div>

          <div className="row g-3">
            <div className="col-lg-6">
              <Card title="Ventas por hora">
                <SalesChartComponent data={kpis.salesByHour} />
              </Card>
            </div>
            <div className="col-lg-6">
              <Card title="Lead time (ultimas entregas)">
                <LeadTimeChartComponent data={kpis.recentLeadTimes} />
              </Card>
            </div>
            <div className="col-lg-6">
              <Card title="Productos mas vendidos">
                <TopProductsChartComponent data={top} />
              </Card>
            </div>
            <div className="col-lg-6">
              <Card title="Pedidos por estado">
                <ul className="list-group list-group-flush">
                  {Object.entries(kpis.ordersByStatus).map(([status, n]) => (
                    <li key={status} className="list-group-item d-flex justify-content-between px-0">
                      <span>{status}</span>
                      <strong>{n}</strong>
                    </li>
                  ))}
                </ul>
              </Card>
            </div>
          </div>
        </>
      )}
      {!kpis && !error && <p>Cargando KPIs...</p>}
    </div>
  );
}

function Kpi({ title, value }: { title: string; value: string }) {
  return (
    <div className="col-6 col-lg-3">
      <div className="card shadow-sm h-100">
        <div className="card-body">
          <div className="text-muted small">{title}</div>
          <div className="fs-3 fw-semibold">{value}</div>
        </div>
      </div>
    </div>
  );
}

function Card({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div className="card shadow-sm h-100">
      <div className="card-body">
        <h6 className="card-title">{title}</h6>
        {children}
      </div>
    </div>
  );
}

function getErrorMessage(err: unknown): string {
  if (err && typeof err === 'object' && 'response' in err) {
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const response = (err as any).response;
    return response?.data?.message || 'Error al conectar con la API.';
  }
  return 'Error al conectar con la API.';
}
