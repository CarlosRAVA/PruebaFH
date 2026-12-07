import { describe, expect, it } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import React from 'react';
import { CartProvider, useCart } from '../context/CartContext';
import { CatProduct } from '../types/models';

const prod1: CatProduct = {
  id: '14302',
  name: 'ABIB 100',
  status: 'ACTIVE',
  idServicio: '2284',
  servicio: 'ABIB',
  idProducto: '14302',
  nombreProducto: 'ABIB 100',
  descripcion: 'Recarga $100',
  precio: 100,
  categoria: 'Recargas y Telefonía',
  tipoFront: '1',
  disponible: true,
};

const prod2: CatProduct = {
  id: '14293',
  name: 'ABIB 50',
  status: 'ACTIVE',
  idServicio: '2284',
  servicio: 'ABIB',
  idProducto: '14293',
  nombreProducto: 'ABIB 50',
  descripcion: 'Recarga $50',
  precio: 50,
  categoria: 'Recargas y Telefonía',
  tipoFront: '1',
  disponible: true,
};

const wrapper = ({ children }: { children: React.ReactNode }) => <CartProvider>{children}</CartProvider>;

describe('CartContext - Gestión del carrito de pagos', () => {
  it('agrega productos sin duplicar, calcula total seleccionado y elimina elementos', () => {
    const { result } = renderHook(() => useCart(), { wrapper });

    act(() => {
      expect(result.current.addItem(prod1)).toBe(true);
      expect(result.current.addItem(prod1)).toBe(false);
      expect(result.current.addItem(prod2)).toBe(true);
    });

    expect(result.current.totalCount).toBe(2);
    expect(result.current.selectedTotal).toBe(150);

    act(() => {
      result.current.toggleSelect('14293');
    });
    expect(result.current.selectedTotal).toBe(100);

    act(() => {
      result.current.removeItem('14302');
    });
    expect(result.current.totalCount).toBe(1);
  });

  it('limpia el carrito automáticamente al recibir el evento gestopago:logout', () => {
    const { result } = renderHook(() => useCart(), { wrapper });

    act(() => {
      result.current.addItem(prod1);
    });
    expect(result.current.totalCount).toBe(1);

    act(() => {
      window.dispatchEvent(new Event('gestopago:logout'));
    });
    expect(result.current.totalCount).toBe(0);
    expect(sessionStorage.getItem('gp_web_cart')).toBeNull();
  });
});
