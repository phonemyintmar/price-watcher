import {
  CartesianGrid,
  Line,
  LineChart,
  ReferenceArea,
  ReferenceDot,
  ReferenceLine,
  Tooltip,
  XAxis,
  YAxis,
  type TooltipContentProps,
} from 'recharts'
import { formatThb } from '../../domain/pricing'
import type { PriceLow, PricePoint } from '../../domain/types'
import { EmptyState } from '../../ui'
import s from './PriceChart.module.css'

interface ChartPoint {
  t: number
  price: number
  inStock: boolean
}

const dayFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' })
const timeFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' })
const axisPrice = new Intl.NumberFormat('en-US', { notation: 'compact', maximumFractionDigits: 1 })

const lowText = (low: PriceLow) => `${formatThb(low.price)} on ${dayFormat.format(new Date(low.timestamp))}`

type Anchor = 'start' | 'middle' | 'end'

// Lows are the bottom of the line, so their labels go underneath it. Short text (date is in the legend)
// so they fit on phones.
function LowLabel({ viewBox, text, anchor }: { viewBox?: { x: number; y: number; width: number; height: number }; text: string; anchor: Anchor }) {
  if (!viewBox) return null
  return (
    <text
      x={viewBox.x + viewBox.width / 2}
      y={viewBox.y + viewBox.height + 14}
      textAnchor={anchor}
      fill="var(--price-down)"
      fontSize={12}
      fontWeight={600}
    >
      {text}
    </text>
  )
}

// Spans where the item was sold out: from the first out-of-stock point to the next in-stock one.
function outOfStockSpans(data: ChartPoint[]): [number, number][] {
  const spans: [number, number][] = []
  let start: number | null = null
  for (const p of data) {
    if (!p.inStock && start === null) start = p.t
    if (p.inStock && start !== null) {
      spans.push([start, p.t])
      start = null
    }
  }
  if (start !== null) spans.push([start, data[data.length - 1].t])
  return spans
}

function ChartTooltip({ active, payload }: TooltipContentProps) {
  const point = payload?.[0]?.payload as ChartPoint | undefined
  if (!active || !point) return null
  return (
    <div className={s.tooltip}>
      <strong>{formatThb(point.price)}</strong>
      <span>{timeFormat.format(point.t)}</span>
      {!point.inStock && <span className={s.oos}>Out of stock</span>}
    </div>
  )
}

/** Price over time with the target line, the all-time and 30-day lows marked, and sold-out spans shaded. */
export function PriceChart({
  history,
  targetPrice,
  allTimeLow,
  low30d,
}: {
  history: PricePoint[]
  targetPrice: number | null
  allTimeLow: PriceLow | null
  low30d: PriceLow | null
}) {
  if (history.length === 0) {
    return <EmptyState title="No price history in this range">Prices appear here after the next check.</EmptyState>
  }
  const data: ChartPoint[] = history.map((p) => ({ t: Date.parse(p.timestamp), price: p.price, inStock: p.inStock }))
  const first = data[0].t
  const last = data[data.length - 1].t
  const prices = data.map((d) => d.price).concat(targetPrice ?? [])
  const min = Math.min(...prices)
  const max = Math.max(...prices)
  const pad = (max - min) * 0.15 || max * 0.05 // also leaves room under the lows for their labels
  // Low labels sit under the line, so the target label goes on the other side of the target line.
  const targetBelowLine = targetPrice !== null && targetPrice < Math.min(...data.map((d) => d.price))
  const sameLow = allTimeLow !== null && low30d !== null && allTimeLow.timestamp === low30d.timestamp
  const at = (low: PriceLow) => (Date.parse(low.timestamp) - first) / (last - first || 1)
  // A low outside the selected range has no point on the line; it is still listed in the legend.
  const markers = (
    sameLow
      ? [{ low: allTimeLow, label: 'All-time & 30-day', ring: false }]
      : [
          { low: allTimeLow, label: 'All-time', ring: false },
          { low: low30d, label: '30-day', ring: true },
        ]
  )
    .filter((m): m is { low: PriceLow; label: string; ring: boolean } => m.low !== null && at(m.low) >= 0)
    .sort((a, b) => at(a.low) - at(b.low))
  // Two labels point away from each other so they never overlap; near an edge they point inwards.
  const anchor = (low: PriceLow, i: number): Anchor =>
    at(low) < 0.15 ? 'start' : at(low) > 0.85 ? 'end' : markers.length === 1 ? 'middle' : i === 0 ? 'end' : 'start'

  return (
    <figure className={s.figure}>
      <div className={s.chart}>
        <LineChart responsive data={data} style={{ width: '100%', height: '100%' }} margin={{ top: 16, right: 16, bottom: 4, left: 0 }}>
          <CartesianGrid stroke="var(--line)" strokeDasharray="2 4" vertical={false} />
          {outOfStockSpans(data).map(([x1, x2]) => (
            <ReferenceArea
              key={x1}
              x1={x1}
              x2={x2}
              fill="var(--warn-bg)"
              fillOpacity={0.8}
              // Spans are often a few days wide, too narrow for a label; the legend explains the shading.
            />
          ))}
          <XAxis
            dataKey="t"
            type="number"
            scale="time"
            domain={[first, last]}
            tickFormatter={(t: number) => dayFormat.format(t)}
            tick={{ fill: 'var(--ink-soft)', fontSize: 12 }}
            stroke="var(--line-strong)"
            minTickGap={24}
          />
          <YAxis
            domain={[Math.max(0, Math.floor(min - pad)), Math.ceil(max + pad)]}
            tickFormatter={(v: number) => `฿${axisPrice.format(v)}`}
            tick={{ fill: 'var(--ink-soft)', fontSize: 12 }}
            stroke="var(--line-strong)"
            width={56}
          />
          <Tooltip content={ChartTooltip} />
          {targetPrice !== null && (
            <ReferenceLine
              y={targetPrice}
              stroke="var(--info)"
              strokeDasharray="6 4"
              strokeWidth={1.5}
              label={{ value: `Target ${formatThb(targetPrice)}`, position: targetBelowLine ? 'insideTopRight' : 'insideBottomRight', fill: 'var(--info)', fontSize: 12, fontWeight: 600 }}
            />
          )}
          <Line
            type="stepAfter"
            dataKey="price"
            stroke="var(--ink)"
            strokeWidth={2}
            dot={false}
            activeDot={{ r: 4, fill: 'var(--ink)' }}
            isAnimationActive={false}
          />
          {markers.map(({ low, label, ring }, i) => (
            <ReferenceDot
              key={label}
              x={Date.parse(low.timestamp)}
              y={low.price}
              r={5}
              fill={ring ? 'var(--surface)' : 'var(--price-down)'}
              stroke={ring ? 'var(--price-down)' : 'var(--surface)'}
              strokeWidth={2}
              label={(props: { viewBox?: { x: number; y: number; width: number; height: number } }) => (
                <LowLabel viewBox={props.viewBox} text={`${label} ${formatThb(low.price)}`} anchor={anchor(low, i)} />
              )}
            />
          ))}
        </LineChart>
      </div>
      <figcaption className={s.legend}>
        <span>
          <i className={s.keyLine} /> Price
        </span>
        {targetPrice !== null && (
          <span>
            <i className={s.keyTarget} /> Target {formatThb(targetPrice)}
          </span>
        )}
        {allTimeLow && (
          <span>
            <i className={s.keyDot} /> All-time low {lowText(allTimeLow)}
          </span>
        )}
        {low30d && !sameLow && (
          <span>
            <i className={s.keyRing} /> 30-day low {lowText(low30d)}
          </span>
        )}
        {data.some((d) => !d.inStock) && (
          <span>
            <i className={s.keyOos} /> Out of stock
          </span>
        )}
      </figcaption>
    </figure>
  )
}
