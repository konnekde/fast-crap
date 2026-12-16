function pick(a, b) {
  if (a) {
    return 1;
  }
  return a || b ? 2 : 3;
}

function kind(n) {
  switch (n) {
    case 1:
      return 'one';
    case 2:
      return 'two';
    default:
      return 'many';
  }
}

function greet(name = 'you') {
  return `hi ${name}`;
}

module.exports = { pick, kind, greet };
