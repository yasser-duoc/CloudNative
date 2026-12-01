import { useEffect, useState } from 'react';
import httpClient from '../services/httpClient';

export default function ReportsPage() {
  const [kpis, setKpis] = useState({});
  const [raw, setRaw] = useState([]);
  const [error, setError] = useState('');
  const downloadPdf = (workOrderId) => {
    httpClient.get(`/api/report/workorders/${workOrderId}/pdf`, { responseType: 'blob' })
      .then(({ data }) => {
        const url = URL.createObjectURL(data);
        const link = document.createElement('a');
        link.href = url;
        link.download = `work-order-${workOrderId}.pdf`;
        link.click();
        window.setTimeout(() => URL.revokeObjectURL(url), 1000);
      })
      .catch(() => setError(`No fue posible descargar el informe de la orden #${workOrderId}.`));
  };
  useEffect(() => { Promise.all([httpClient.get('/api/report/kpis'), httpClient.get('/api/report/kpis/raw')]).then(([summary, detail]) => { setKpis(summary.data || {}); setRaw(detail.data || []); }).catch(() => setError('No fue posible cargar la reportería.')); }, []);
  const closedOrders = [...new Set(raw.filter((item) => item.status === 'CERRADA').map((item) => item.workOrderId))];
  return <main className="page"><section className="page-heading"><div><p className="eyebrow">Administración / Análisis</p><h2>Reportería</h2><p className="page-description">Indicadores operativos registrados por DigitalFix.</p></div></section>{error && <p className="alert alert-error">{error}</p>}<section className="metric-grid">{Object.entries(kpis).map(([name, value]) => <div className="metric-card" key={name}><span>{name.replaceAll('_', ' ')}</span><strong>{value}</strong></div>)}</section><section className="orders-card"><div className="card-header"><div><h3>Informes de órdenes cerradas</h3><p>Generados de forma asíncrona al cerrar una orden.</p></div></div>{closedOrders.length === 0 ? <div className="empty-state">Todavía no hay órdenes cerradas con informe disponible.</div> : <div className="form-grid">{closedOrders.map((id) => <button className="button button-outline" key={id} onClick={() => downloadPdf(id)}>Descargar informe #{id}</button>)}</div>}</section><section className="orders-card"><div className="card-header"><div><h3>Detalle de métricas</h3><p>Eventos utilizados para construir los indicadores.</p></div></div><div className="table-wrapper"><table><thead><tr><th>Métrica</th><th>Orden</th><th>Estado</th><th>Valor</th></tr></thead><tbody>{raw.map((item) => <tr key={item.id}><td>{item.metricName}</td><td>#{item.workOrderId}</td><td>{item.status || '—'}</td><td>{item.metricValue}</td></tr>)}</tbody></table></div></section></main>;
}
