const ONES = [
  'zero',
  'one',
  'two',
  'three',
  'four',
  'five',
  'six',
  'seven',
  'eight',
  'nine',
  'ten',
  'eleven',
  'twelve',
  'thirteen',
  'fourteen',
  'fifteen',
  'sixteen',
  'seventeen',
  'eighteen',
  'nineteen',
];

const TENS = ['', '', 'twenty', 'thirty', 'forty', 'fifty'];

function numberWord(value: number): string {
  if (value < 20) return ONES[value] ?? String(value);
  const tens = Math.floor(value / 10);
  const ones = value % 10;
  const tensWord = TENS[tens] ?? '';
  return ones === 0 ? tensWord : `${tensWord}-${ONES[ones] ?? String(ones)}`;
}

/** Spoken clock for assistive technology, e.g. "one minute thirty seconds". */
export function spokenClock(milliseconds: number): string {
  const totalSeconds = Math.max(0, Math.floor(milliseconds / 1000));
  const minutes = Math.floor(totalSeconds / 60);
  const seconds = totalSeconds % 60;
  const minutePart = minutes === 0 ? '' : `${numberWord(minutes)} ${minutes === 1 ? 'minute' : 'minutes'}`;
  const secondPart = `${numberWord(seconds)} ${seconds === 1 ? 'second' : 'seconds'}`;
  return minutePart === '' ? secondPart : `${minutePart} ${secondPart}`;
}

/** Spoken ratio, e.g. "one to fifteen point five". */
export function spokenRatio(tenths: number): string {
  const whole = Math.floor(tenths / 10);
  const fraction = tenths % 10;
  const fractionPart = fraction === 0 ? '' : ` point ${numberWord(fraction)}`;
  return `one to ${numberWord(whole)}${fractionPart}`;
}
