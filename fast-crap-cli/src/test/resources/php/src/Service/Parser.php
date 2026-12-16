<?php
namespace App\Service;

abstract class Parser
{
    abstract public function name(): string;

    public function parse(array $tokens): array
    {
        $out = [];
        foreach ($tokens as $token) {
            if ($token === '' || $token === null) {
                continue;
            }
            $out[] = $token;
        }
        return $out;
    }

    public function kind(int $n): string
    {
        return match (true) {
            $n > 10 => 'big',
            $n > 5 => 'medium',
            default => 'small',
        };
    }

    public function mapper(): callable
    {
        return function ($x) { return $x + 1; };
    }

    public function doubler(): callable
    {
        return fn ($x) => $x * 2;
    }
}
