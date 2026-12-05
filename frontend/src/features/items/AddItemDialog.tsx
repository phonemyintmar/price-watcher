import { useId, useState, type FormEvent } from 'react'
import type { UrlPreview } from '../../api/PriceWatcherApi'
import { useApi } from '../../api/hooks'
import { detectPlatform } from '../../domain/platform'
import type { WatchedItem } from '../../domain/types'
import { Button, Dialog, ItemImage, NumberField, PlatformBadge, Price, SelectField, TextField, errorMessage } from '../../ui'
import s from './Items.module.css'
import { parseTarget } from './items'

const UNSUPPORTED = 'Only Lazada, Shopee and Shein Thailand product links are supported.'
/** Pre-filled target: this much below today's price. */
const SUGGESTED_TARGET_DISCOUNT = 0.1

const toError = (err: unknown) => errorMessage(err instanceof Error ? err : new Error(String(err)))

/**
 * Paste a link → preview → (Shein: pick a size) → target → save. Mount it to open it, so each
 * opening starts from a blank form.
 */
export function AddItemDialog({ onClose, onAdded }: { onClose: () => void; onAdded: (item: WatchedItem) => void }) {
  const api = useApi()
  const formId = useId()
  const [url, setUrl] = useState('')
  const [preview, setPreview] = useState<UrlPreview | null>(null)
  const [variant, setVariant] = useState('')
  const [target, setTarget] = useState('')
  const [errors, setErrors] = useState<{ url?: string; variant?: string; target?: string; save?: string }>({})
  const [busy, setBusy] = useState(false)

  const lookUp = async () => {
    if (!detectPlatform(url)) return setErrors({ url: UNSUPPORTED })
    setBusy(true)
    setErrors({})
    try {
      const found = await api.previewUrl(url.trim())
      setPreview(found)
      setVariant('')
      setTarget(found.currentPrice === null ? '' : String(Math.round(found.currentPrice * (1 - SUGGESTED_TARGET_DISCOUNT))))
    } catch (err) {
      setErrors({ url: toError(err) })
    } finally {
      setBusy(false)
    }
  }

  const save = async (found: UrlPreview) => {
    const parsed = parseTarget(target)
    const problems = {
      variant: found.variantRequired && !variant ? 'Pick the size you want to watch.' : undefined,
      target: parsed.error ?? undefined,
    }
    if (problems.variant || problems.target) return setErrors(problems)
    setBusy(true)
    setErrors({})
    try {
      onAdded(await api.addItem({ url: found.url, variant: variant || null, targetPrice: parsed.value }))
    } catch (err) {
      setErrors({ save: toError(err) })
      setBusy(false)
    }
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    void (preview ? save(preview) : lookUp())
  }

  return (
    <Dialog
      open
      title="Watch a new item"
      onClose={onClose}
      actions={
        <>
          <Button variant="ghost" onClick={onClose} disabled={busy}>
            Cancel
          </Button>
          <Button variant="primary" type="submit" form={formId} busy={busy}>
            {preview ? 'Add to watchlist' : 'Look up'}
          </Button>
        </>
      }
    >
      <form id={formId} className={s.addForm} onSubmit={submit} noValidate>
        {!preview ? (
          <TextField
            label="Product link"
            type="url"
            placeholder="https://www.lazada.co.th/products/…"
            hint="Paste a Lazada, Shopee or Shein Thailand link. Short links work too."
            value={url}
            onChange={(e) => setUrl(e.target.value)}
            error={errors.url}
            autoFocus
            required
          />
        ) : (
          <>
            <div className={s.preview}>
              <ItemImage src={preview.imageUrl} title={preview.title} platform={preview.platform} size={64} />
              <div className={s.previewText}>
                <strong>{preview.title}</strong>
                <span className={s.meta}>
                  <PlatformBadge platform={preview.platform} />
                  {preview.shop}
                  {!preview.inStock && ' · Out of stock'}
                </span>
                <Price price={preview.currentPrice} original={preview.originalPrice} size="sm" />
              </div>
            </div>
            <Button size="sm" variant="ghost" onClick={() => setPreview(null)} disabled={busy}>
              Use a different link
            </Button>
            {preview.variantOptions.length > 0 && (
              <SelectField
                label={preview.variantRequired ? 'Size' : 'Variant (optional)'}
                hint={preview.variantRequired ? 'Shein prices and stock differ by size, so pick the one you want.' : undefined}
                value={variant}
                onChange={(e) => setVariant(e.target.value)}
                error={errors.variant}
                required={preview.variantRequired}
              >
                <option value="">{preview.variantRequired ? 'Choose a size' : 'Any'}</option>
                {preview.variantOptions.map((option) => (
                  <option key={option} value={option}>
                    {option}
                  </option>
                ))}
              </SelectField>
            )}
            <NumberField
              label="Target price"
              prefix="฿"
              min={0}
              step="any"
              hint="Suggested: 10% below today's price. Leave empty for no target."
              value={target}
              onChange={(e) => setTarget(e.target.value)}
              error={errors.target}
            />
          </>
        )}
        {errors.save && (
          <p className={s.error} role="alert">
            {errors.save}
          </p>
        )}
      </form>
    </Dialog>
  )
}
