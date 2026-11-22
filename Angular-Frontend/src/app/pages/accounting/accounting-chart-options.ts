import { translate } from '@jsverse/transloco';
import type { EChartsOption } from 'echarts';
import { AccountingDashboardDTO } from '../../models/dto/response/accounting-response-dto';

export interface AccountingCharts {
  statuses: EChartsOption;
  trend: EChartsOption;
  roomTypes: EChartsOption;
  services: EChartsOption;
}

// Una reserva con check-in se presenta como estancia en curso.
export function statusLabel(status: string): string {
  return translate(
    status === 'CHECKED_IN' ? 'accounting.inProgress' : `enums.reservationStatus.${status}`,
  );
}

const colors = ['#c39858', '#467e88', '#42765b', '#8780a0', '#be6c67'];

// ECharts dibuja en canvas y no entiende var(). Se leen los valores ya resueltos del tema activo.
function themeColor(name: string): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

// Ejes y líneas de guía con los colores del tema.
function axisTheme() {
  return {
    axisLine: { lineStyle: { color: themeColor('--line-strong') } },
    splitLine: { lineStyle: { color: themeColor('--line') } },
  };
}

// ECharts dibuja en canvas y necesita tamaños numéricos en píxeles en lugar de variables CSS.
function chartTextSize(size: '--text-s' | '--text-xxl'): number {
  // El navegador resuelve valores responsivos como clamp antes de pasarlos a ECharts.
  const sample = document.createElement('span');
  sample.style.fontSize = `var(${size})`;
  sample.style.display = 'none';
  document.body.appendChild(sample);
  const pixels = parseFloat(getComputedStyle(sample).fontSize);
  sample.remove();
  return pixels;
}

// Es una función para traducir los títulos de la barra de herramientas al construir cada gráfico.
function baseOptions(): EChartsOption {
  return {
    color: colors,
    textStyle: {
      fontFamily: 'Cormorant Garamond, Georgia, serif',
      fontSize: chartTextSize('--text-s'),
      color: themeColor('--text-muted')
    },
    aria: { enabled: true, decal: { show: true } },
    // richText dibuja la ayuda en el gráfico. Los conceptos del catálogo no se interpretan como HTML.
    tooltip: { trigger: 'axis', renderMode: 'richText', confine: true },
    toolbox: {
      right: 0,
      feature: {
        restore: { title: translate('accounting.charts.resetView') },
        saveAsImage: { title: translate('accounting.charts.download') },
      },
    },
  };
}

/** Convierte los agregados en opciones de presentación. No calcula estadísticas de negocio. */
export function buildAccountingCharts(data: AccountingDashboardDTO): AccountingCharts {
  const base = baseOptions();
  return {
    statuses: statusChartOptions(
      data,
      base
    ),
    trend: trendChartOptions(
      data,
      base
    ),
    roomTypes: roomTypeChartOptions(
      data,
      base
    ),
    services: serviceChartOptions(
      data,
      base
    ),
  };
}

function statusChartOptions(
  data: AccountingDashboardDTO,
  base: EChartsOption
): EChartsOption {
  const total = data
    .statuses
    .reduce(
    (
      sum,
      item
    ) => sum + item.reservations,
    0
  );
  return {
    ...base,
    tooltip: {
      trigger: 'item',
      renderMode: 'richText',
      confine: true,
      formatter: '{b}: {c} ({d}%)',
    },
    legend: {
      bottom: 0,
      type: 'scroll',
      textStyle: { color: themeColor('--text-muted') }
    },
    graphic: [
      {
        type: 'text',
        left: 'center',
        top: '38%',
        style: {
          text: String(total),
          fill: themeColor('--text'),
          font: `600 ${chartTextSize('--text-xxl')}px Cormorant Garamond`,
        },
      },
      {
        type: 'text',
        left: 'center',
        top: '51%',
        style: {
          text: translate('accounting.charts.reservationsUnit'),
          fill: themeColor('--text-muted'),
          font: `${chartTextSize('--text-s')}px Cormorant Garamond`
        },
      },
    ],
    series: [
      {
        name: translate('accounting.charts.reservations'),
        type: 'pie',
        radius: ['50%', '72%'],
        center: ['50%', '44%'],
        avoidLabelOverlap: true,
        stillShowZeroSum: false,
        selectedMode: 'single',
        itemStyle: {
          borderRadius: 6,
          borderColor: themeColor('--surface'),
          borderWidth: 3,
        },
        label: { show: false },
        emphasis: {
          scaleSize: 8,
          label: {
            show: true,
            formatter: '{b}\n{d}%',
            fontWeight: 'bold'
          },
        },
        data: data
          .statuses
          .map((item) => ({
          name: statusLabel(item.status),
          value: item.reservations,
        })),
      },
    ],
  };
}

function trendChartOptions(
  data: AccountingDashboardDTO,
  base: EChartsOption
): EChartsOption {
  return {
    ...base,
    grid: {
      left: 45,
      right: 20,
      top: 45,
      bottom: 85
    },
    xAxis: {
      ...axisTheme(),
      type: 'category',
      data: data
        .trend
        .map((item) => item.date),
      boundaryGap: false,
      axisLabel: { hideOverlap: true, color: themeColor('--text-muted') },
    },
    yAxis: {
      ...axisTheme(),
      type: 'value',
      minInterval: 1,
      axisLabel: { color: themeColor('--text-muted') },
    },
    // El zoom ofrece gesto y deslizador. filterMode none cambia la ventana visible sin retirar puntos de la serie.
    dataZoom: [
      {
        type: 'inside',
        filterMode: 'none'
      },
      {
        type: 'slider',
        bottom: 10,
        height: 24,
        borderColor: themeColor('--line-strong'),
      },
    ],
    series: [
      {
        name: translate('accounting.charts.created'),
        type: 'line',
        smooth: 0.2,
        symbolSize: 7,
        areaStyle: { opacity: 0.12 },
        lineStyle: { width: 3 },
        data: data
          .trend
          .map((item) => item.reservations),
      },
    ],
  };
}

function roomTypeChartOptions(
  data: AccountingDashboardDTO,
  base: EChartsOption
): EChartsOption {
  return {
    ...base,
    legend: {
      bottom: 0,
      textStyle: { color: themeColor('--text-muted') }
    },
    grid: {
      left: 10,
      right: 25,
      top: 45,
      bottom: 55,
      containLabel: true
    },
    xAxis: {
      ...axisTheme(),
      type: 'value',
      minInterval: 1,
      axisLabel: { color: themeColor('--text-muted') },
    },
    yAxis: {
      ...axisTheme(),
      type: 'category',
      inverse: true,
      data: data
        .roomTypes
        .map((item) => item.name),
      axisLabel: {
        color: themeColor('--text-muted'),
        width: 125,
        overflow: 'truncate'
      },
    },
    series: [
      {
        name: translate('accounting.charts.reservations'),
        type: 'bar',
        data: data
          .roomTypes
          .map((item) => item.reservations),
        barMaxWidth: 16,
      },
      {
        name: translate('accounting.charts.bookedNights'),
        type: 'bar',
        data: data
          .roomTypes
          .map((item) => item.nights),
        barMaxWidth: 16,
      },
    ],
  };
}

function serviceChartOptions(
  data: AccountingDashboardDTO,
  base: EChartsOption
): EChartsOption {
  return {
    ...base,
    grid: {
      left: 10,
      right: 30,
      top: 40,
      bottom: 15,
      containLabel: true
    },
    xAxis: {
      ...axisTheme(),
      type: 'value',
      minInterval: 1,
      axisLabel: { color: themeColor('--text-muted') },
    },
    yAxis: {
      ...axisTheme(),
      type: 'category',
      inverse: true,
      data: data
        .services
        .map((item) => item.name),
      axisLabel: {
        color: themeColor('--text-muted'),
        width: 125,
        overflow: 'truncate'
      },
    },
    series: [
      {
        name: translate('accounting.charts.unitsContracted'),
        type: 'bar',
        barMaxWidth: 20,
        itemStyle: {
          color: '#467e88',
          borderRadius: [0, 4, 4, 0]
        },
        data: data
          .services
          .map((item) => item.quantity),
      },
    ],
  };
}
