import React, { useState } from 'react';
import { Store, X, Star, MapPin, ShoppingBag, Check } from 'lucide-react';
import { useVybe } from '../context/VybeContext';
import { OfficialBadge } from '../components/Badges';

export const ShopDetailModal: React.FC = () => {
  const { selectedShop, closeModal } = useVybe();
  const [orderConfirmedItem, setOrderConfirmedItem] = useState<string | null>(null);

  if (!selectedShop) return null;

  const handleOrder = (itemName: string) => {
    setOrderConfirmedItem(itemName);
    setTimeout(() => setOrderConfirmedItem(null), 3000);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-fade-in"
      onClick={closeModal}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label={selectedShop.businessName}
        onClick={(e) => e.stopPropagation()}
        className="relative w-full max-w-xl max-h-[90vh] overflow-y-auto bg-[var(--vybe-surface)] border border-[var(--vybe-border)] rounded-3xl shadow-2xl overflow-hidden text-[var(--vybe-text)] no-scrollbar"
      >
        {/* Cover */}
        <div className="h-44 w-full relative">
          {selectedShop.coverUrl ? (
            <img
              src={selectedShop.coverUrl}
              alt={selectedShop.businessName}
              className="w-full h-full object-cover"
            />
          ) : (
            <div className="w-full h-full bg-gradient-to-br from-[var(--vybe-elevated)] via-[var(--vybe-surface)] to-[var(--vybe-bg)]" />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[var(--vybe-surface)] via-transparent to-transparent" />
          <button
            type="button"
            onClick={closeModal}
            aria-label="Close"
            className="absolute top-4 right-4 p-2 rounded-full bg-black/60 text-white keep-white hover:bg-black/80 cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Content */}
        <div className="p-6 -mt-12 relative space-y-5">
          <div className="flex items-center gap-4">
            {selectedShop.logoUrl ? (
              <img
                src={selectedShop.logoUrl}
                alt={selectedShop.businessName}
                className="w-20 h-20 rounded-2xl object-cover border-4 border-[var(--vybe-surface)] shadow-xl"
              />
            ) : (
              <div className="w-20 h-20 rounded-2xl bg-[var(--vybe-elevated)] border-4 border-[var(--vybe-surface)] shadow-xl flex items-center justify-center text-amber-400 shrink-0">
                <Store className="w-8 h-8" />
              </div>
            )}
            <div>
              <div className="flex items-center gap-1.5">
                <h2 className="text-xl font-bold brand-font text-[var(--vybe-text)]">{selectedShop.businessName}</h2>
                <OfficialBadge badge="SHOP_GOLD" size="md" />
              </div>
              <p className="text-xs text-[var(--vybe-active-violet)] font-semibold">{selectedShop.category}</p>
              <div className="flex items-center gap-1.5 mt-1 text-xs text-amber-400">
                <Star className="w-3.5 h-3.5 fill-current" />
                <span className="font-bold">{selectedShop.rating}</span>
                <span className="text-[var(--vybe-text-secondary)]">({selectedShop.reviewsCount} customer reviews)</span>
              </div>
            </div>
          </div>

          <p className="text-xs text-[var(--vybe-text-secondary)] leading-relaxed">
            {selectedShop.description}
          </p>

          {/* Shop Meta */}
          <div className="p-3.5 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text-secondary)] space-y-1.5">
            <div className="flex items-center gap-2 text-[var(--vybe-text)]">
              <MapPin className="w-3.5 h-3.5 text-amber-400" />
              <span>{selectedShop.locationAddress}</span>
            </div>
            <div className="flex items-center gap-4 text-[var(--vybe-text-muted)] text-[11px] pt-1">
              <span>Hours: {selectedShop.openingHours}</span>
              <span>Contact: {selectedShop.contactPhone}</span>
            </div>
          </div>

          {/* Order confirmation toast */}
          {orderConfirmedItem && (
            <div className="p-3 rounded-xl bg-emerald-500/20 border border-emerald-500/40 text-emerald-300 text-xs flex items-center gap-2">
              <Check className="w-4 h-4 text-emerald-400" />
              <span>Order request for <strong>{orderConfirmedItem}</strong> sent directly to {selectedShop.businessName}!</span>
            </div>
          )}

          {/* Catalog items */}
          <div className="space-y-3">
            <h3 className="text-xs font-bold text-[var(--vybe-text-secondary)] uppercase tracking-wider flex items-center gap-1.5">
              <ShoppingBag className="w-4 h-4 text-[var(--vybe-active-violet)]" />
              Featured Artisan Catalog
            </h3>
            <div className="space-y-2.5">
              {selectedShop.catalog.map(item => (
                <div
                  key={item.id}
                  className="p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] flex items-center justify-between gap-3"
                >
                  {item.imageUrl ? (
                    <img
                      src={item.imageUrl}
                      alt={item.name}
                      className="w-14 h-14 rounded-xl object-cover shrink-0"
                    />
                  ) : (
                    <div className="w-14 h-14 rounded-xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] flex items-center justify-center text-[var(--vybe-active-violet)] shrink-0">
                      <ShoppingBag className="w-5 h-5" />
                    </div>
                  )}
                  <div className="flex-1 min-w-0">
                    <h4 className="text-xs font-bold text-[var(--vybe-text)] truncate">{item.name}</h4>
                    <p className="text-[11px] text-[var(--vybe-text-secondary)] line-clamp-1">{item.description}</p>
                    <span className="text-xs font-bold text-amber-400 mt-0.5 block">{item.priceFormatted}</span>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleOrder(item.name)}
                    className="px-3 py-1.5 bg-[var(--vybe-accent)] text-[var(--vybe-on-accent)] text-xs font-bold rounded-lg shadow shrink-0 cursor-pointer hover:opacity-90"
                  >
                    Request
                  </button>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
