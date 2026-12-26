import { act, renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CartProvider, useCart } from './CartContext';
import { productService } from '../services/productService';

vi.mock('../services/productService', () => ({ productService: { getProductsByIds: vi.fn() } }));

const bread = { id: 1, name: 'Sourdough', price: 120, availableQuantity: 5 };
const cake = { id: 2, name: 'Plum Cake', price: 450.5, availableQuantity: 2 };

const saveCart = (...items) => localStorage.setItem('bakery_cart', JSON.stringify(items));
const renderCart = () => renderHook(() => useCart(), { wrapper: CartProvider }).result;
const quantities = (cart) => cart.current.cartItems.map((item) => item.quantity);

beforeEach(() => {
  productService.getProductsByIds.mockReset().mockResolvedValue([]);
});

describe('adding and changing items', () => {
  it('adds products, totals them and remembers the cart', () => {
    const cart = renderCart();

    act(() => cart.current.addToCart(bread, 2));
    act(() => cart.current.addToCart(cake));

    expect(cart.current.totalItemsCount).toBe(3);
    expect(cart.current.totalAmount).toBeCloseTo(690.5);
    expect(JSON.parse(localStorage.getItem('bakery_cart'))).toHaveLength(2);
  });

  it('adds to the existing line and stops at the available stock', () => {
    const cart = renderCart();

    act(() => cart.current.addToCart(bread, 4));
    act(() => cart.current.addToCart(bread, 4));

    expect(quantities(cart)).toEqual([5]);
  });

  it('reports how many were added, every time', () => {
    const cart = renderCart();
    const results = [];

    act(() => results.push(cart.current.addToCart(bread, 2)));
    act(() => results.push(cart.current.addToCart(bread, 2)));
    act(() => results.push(cart.current.addToCart(bread, 2)));
    act(() => results.push(cart.current.addToCart(bread, 2)));

    expect(results.map((result) => result.addedQuantity)).toEqual([2, 2, 1, 0]);
    expect(results.map((result) => result.success)).toEqual([true, true, true, false]);
  });

  it('counts both when two adds happen before the page updates', () => {
    const cart = renderCart();
    const results = [];

    act(() => {
      results.push(cart.current.addToCart(bread, 3));
      results.push(cart.current.addToCart(bread, 3));
    });

    expect(quantities(cart)).toEqual([5]);
    expect(results.map((result) => result.addedQuantity)).toEqual([3, 2]);
  });

  it('refuses an out-of-stock product', () => {
    const cart = renderCart();
    let result;

    act(() => {
      result = cart.current.addToCart({ ...bread, availableQuantity: 0 });
    });

    expect(result).toEqual({ success: false, reason: 'OUT_OF_STOCK' });
    expect(cart.current.cartItems).toEqual([]);
  });

  it('keeps an edited quantity between 1 and the available stock', () => {
    const cart = renderCart();
    act(() => cart.current.addToCart(bread, 2));

    act(() => cart.current.updateQuantity(1, 99));
    expect(quantities(cart)).toEqual([5]);

    act(() => cart.current.updateQuantity(1, 0));
    expect(quantities(cart)).toEqual([5]);
  });

  it('removes one product, or everything', () => {
    const cart = renderCart();
    act(() => cart.current.addToCart(bread));
    act(() => cart.current.addToCart(cake));

    act(() => cart.current.removeFromCart(1));
    expect(cart.current.cartItems.map((item) => item.name)).toEqual(['Plum Cake']);

    act(() => cart.current.clearCart());
    expect(cart.current.totalItemsCount).toBe(0);
  });

  it.each(['{broken', 'null', '{}'])('starts empty when the saved cart is unreadable: %s', (saved) => {
    localStorage.setItem('bakery_cart', saved);

    expect(renderCart().current.cartItems).toEqual([]);
  });
});

describe('checking a saved cart against the server', () => {
  it('asks only about the products in the cart, and takes the current name and price', async () => {
    saveCart({ ...bread, quantity: 1 });
    productService.getProductsByIds.mockResolvedValue([{ ...bread, name: 'Country Sourdough', price: 135 }]);

    const cart = renderCart();

    await waitFor(() => expect(cart.current.totalAmount).toBe(135));
    expect(cart.current.cartItems[0].name).toBe('Country Sourdough');
    expect(productService.getProductsByIds).toHaveBeenCalledWith([1]);
    expect(cart.current.cartNotice).toBeNull();
  });

  it('lowers a quantity that is no longer available and says so', async () => {
    saveCart({ ...bread, quantity: 5 });
    productService.getProductsByIds.mockResolvedValue([{ ...bread, availableQuantity: 3 }]);

    const cart = renderCart();

    await waitFor(() => expect(quantities(cart)).toEqual([3]));
    expect(cart.current.cartNotice).toMatch(/adjusted to match current available stock/);
  });

  it('says so again when stock drops a second time', async () => {
    saveCart({ ...bread, quantity: 5 });
    productService.getProductsByIds.mockResolvedValue([{ ...bread, availableQuantity: 3 }]);
    const cart = renderCart();
    await waitFor(() => expect(quantities(cart)).toEqual([3]));
    act(() => cart.current.clearCartNotice());

    productService.getProductsByIds.mockResolvedValue([{ ...bread, availableQuantity: 1 }]);
    await act(() => cart.current.validateCart());

    expect(quantities(cart)).toEqual([1]);
    expect(cart.current.cartNotice).toMatch(/adjusted to match current available stock/);
  });

  it('keeps sold-out and withdrawn products in the cart, marked out of stock', async () => {
    saveCart({ ...bread, quantity: 1 }, { ...cake, quantity: 1 });
    productService.getProductsByIds.mockResolvedValue([{ ...bread, availableQuantity: 0 }]);

    const cart = renderCart();

    await waitFor(() => expect(cart.current.cartItems.map((item) => item.isOutOfStock)).toEqual([true, true]));
    expect(cart.current.cartNotice).toMatch(/out of stock/);
  });

  it('leaves the cart as it is when the server cannot be reached', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    saveCart({ ...bread, quantity: 2 });
    productService.getProductsByIds.mockRejectedValue(new Error('offline'));

    const cart = renderCart();
    await act(async () => {});

    expect(quantities(cart)).toEqual([2]);
  });
});
