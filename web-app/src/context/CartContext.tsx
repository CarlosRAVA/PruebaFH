import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { CatProduct } from '../types/models';

export interface CartItem {
  product: CatProduct;
  referencia: string;
  montoVariable: string;
  selected: boolean;
}

interface CartContextValue {
  items: CartItem[];
  totalCount: number;
  selectedItems: CartItem[];
  selectedTotal: number;
  addItem: (product: CatProduct) => boolean;
  removeItem: (idProducto: string) => void;
  toggleSelect: (idProducto: string) => void;
  updateItem: (idProducto: string, patch: Partial<Pick<CartItem, 'referencia' | 'montoVariable' | 'selected'>>) => void;
  removeMany: (ids: string[]) => void;
  clearCart: () => void;
  hasItem: (idProducto: string) => boolean;
}

const CART_STORAGE_KEY = 'gp_web_cart';

const CartContext = createContext<CartContextValue | undefined>(undefined);

function readInitialCart(): CartItem[] {
  try {
    const raw = sessionStorage.getItem(CART_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as CartItem[]) : [];
  } catch {
    return [];
  }
}

function persistCart(items: CartItem[]): void {
  try {
    sessionStorage.setItem(CART_STORAGE_KEY, JSON.stringify(items));
  } catch {
    // Ignorar errores de cuota
  }
}

export function getCartItemPrice(item: CartItem): number {
  const esVariable = item.product.tipoFront === '2' || Number(item.product.precio) <= 0;
  if (esVariable) {
    const n = Number(item.montoVariable || 0);
    return Number.isFinite(n) && n > 0 ? n : 0;
  }
  return Number(item.product.precio || 0);
}

export const CartProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [items, setItems] = useState<CartItem[]>(readInitialCart);
  const itemsRef = useRef<CartItem[]>(items);

  const updateAndPersist = useCallback((updater: (prev: CartItem[]) => CartItem[]) => {
    const next = updater(itemsRef.current);
    itemsRef.current = next;
    persistCart(next);
    setItems(next);
  }, []);

  const addItem = useCallback(
    (product: CatProduct): boolean => {
      const key = product.idProducto || product.id;
      if (itemsRef.current.some((i) => (i.product.idProducto || i.product.id) === key)) {
        return false;
      }
      updateAndPersist((prev) => [
        ...prev,
        {
          product,
          referencia: '',
          montoVariable: Number(product.precio) > 0 ? Number(product.precio).toFixed(2) : '',
          selected: true,
        },
      ]);
      return true;
    },
    [updateAndPersist]
  );

  const removeItem = useCallback(
    (idProducto: string) => {
      updateAndPersist((prev) => prev.filter((i) => (i.product.idProducto || i.product.id) !== idProducto));
    },
    [updateAndPersist]
  );

  const toggleSelect = useCallback(
    (idProducto: string) => {
      updateAndPersist((prev) =>
        prev.map((i) =>
          (i.product.idProducto || i.product.id) === idProducto ? { ...i, selected: !i.selected } : i
        )
      );
    },
    [updateAndPersist]
  );

  const updateItem = useCallback(
    (idProducto: string, patch: Partial<Pick<CartItem, 'referencia' | 'montoVariable' | 'selected'>>) => {
      updateAndPersist((prev) =>
        prev.map((i) => ((i.product.idProducto || i.product.id) === idProducto ? { ...i, ...patch } : i))
      );
    },
    [updateAndPersist]
  );

  const removeMany = useCallback(
    (ids: string[]) => {
      const set = new Set(ids);
      updateAndPersist((prev) => prev.filter((i) => !set.has(i.product.idProducto || i.product.id)));
    },
    [updateAndPersist]
  );

  const clearCart = useCallback(() => {
    updateAndPersist(() => []);
  }, [updateAndPersist]);

  useEffect(() => {
    const handleLogout = () => {
      itemsRef.current = [];
      setItems([]);
      try {
        sessionStorage.removeItem(CART_STORAGE_KEY);
      } catch {
        // Ignorar errores de almacenamiento
      }
    };
    window.addEventListener('gestopago:logout', handleLogout);
    return () => {
      window.removeEventListener('gestopago:logout', handleLogout);
    };
  }, []);

  const hasItem = useCallback(
    (idProducto: string) => items.some((i) => (i.product.idProducto || i.product.id) === idProducto),
    [items]
  );

  const selectedItems = useMemo(() => items.filter((i) => i.selected), [items]);
  const selectedTotal = useMemo(
    () => selectedItems.reduce((sum, item) => sum + getCartItemPrice(item), 0),
    [selectedItems]
  );

  return (
    <CartContext.Provider
      value={{
        items,
        totalCount: items.length,
        selectedItems,
        selectedTotal,
        addItem,
        removeItem,
        toggleSelect,
        updateItem,
        removeMany,
        clearCart,
        hasItem,
      }}
    >
      {children}
    </CartContext.Provider>
  );
};

export function useCart(): CartContextValue {
  const ctx = useContext(CartContext);
  if (!ctx) {
    throw new Error('useCart debe utilizarse dentro de CartProvider.');
  }
  return ctx;
}
