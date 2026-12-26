import { describe, expect, it } from 'vitest';
import { EMPTY_ADDRESS, formatSupplierAddress, parseSupplierAddress } from './supplierAddress';

const saveAgain = (address) => formatSupplierAddress(parseSupplierAddress(address));

describe('supplier addresses', () => {
  it('puts the parts together', () => {
    expect(
      formatSupplierAddress({
        ...EMPTY_ADDRESS,
        addressLine: 'Unit 4, Plot 12',
        landmark: 'Metro Station',
        city: 'Mumbai',
        state: 'Maharashtra',
        postalCode: '400093',
      })
    ).toBe('[Warehouse] Unit 4, Plot 12, Near Metro Station, Mumbai, Maharashtra, PIN: 400093');
  });

  it('takes them apart, with the landmark out of the address line', () => {
    expect(parseSupplierAddress('[Hub] Unit 4, Plot 12, Near Metro Station, Mumbai, Maharashtra, PIN: 400093')).toMatchObject({
      addressLabel: 'Other',
      customAddressLabel: 'Hub',
      addressLine: 'Unit 4, Plot 12',
      landmark: 'Near Metro Station',
      city: 'Mumbai',
      state: 'Maharashtra',
      postalCode: '400093',
    });
  });

  it.each([
    '[Warehouse] Unit 4, Near Metro, Mumbai, Maharashtra, PIN: 400093',
    '[Factory] Unit 4, Near Metro Station, Behind Container Depot, Mumbai, Maharashtra',
    '[Office] 12 Mill Road, Opposite City Mall, Pune',
    '[Store] 3 Lane near Temple, Nearby Colony, Pune, Maharashtra',
    '[Warehouse] Near Metro',
    '[Warehouse]',
  ])('leaves "%s" as it is when saved again', (address) => {
    expect(saveAgain(address)).toBe(address);
  });

  it('repairs a landmark that earlier versions repeated', () => {
    expect(saveAgain('[Warehouse] Unit 4, Near Metro, Near Near Metro, Near Near Metro, Mumbai, Maharashtra')).toBe(
      '[Warehouse] Unit 4, Near Metro, Mumbai, Maharashtra'
    );
    expect(saveAgain('[Office] 1 Road, Opposite Mall, Near Opposite Mall, Pune, Maharashtra')).toBe(
      '[Office] 1 Road, Opposite Mall, Pune, Maharashtra'
    );
  });
});
