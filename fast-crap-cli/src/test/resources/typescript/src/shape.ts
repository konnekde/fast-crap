export abstract class Shape {
  abstract area(): number;

  describe(): string {
    return `${this.constructor.name} with area ${this.area().toFixed(1)}`;
  }
}

export class Circle extends Shape {
  constructor(private readonly radius: number) {
    super();
  }

  area(): number {
    return Math.PI * this.radius ** 2;
  }
}

export interface Named {
  name: string;
}

export type Unwrap<T> = T extends Array<infer U> ? U : T;

export function first<T>(values: T[]): Unwrap<T[]> | undefined {
  return values[0];
}

export const origin = { x: 0, y: 0 } satisfies { x: number; y: number };
