import {Pipe, PipeTransform} from '@angular/core';

/** 45 -> "45 s", 5400 -> "1 h 30 min", 100000 -> "1 d 3 h": the two largest units are enough. */
@Pipe({name: 'duration'})
export class DurationPipe implements PipeTransform {
  transform(seconds: number): string {
    if (Math.round(seconds) < 60) {
      return Math.round(seconds) + ' s';
    }
    const minutes = Math.round(seconds / 60);
    if (minutes < 60) {
      return minutes + ' min';
    }
    const [big, small, bigUnit, smallUnit] = minutes < 24 * 60
      ? [Math.floor(minutes / 60), minutes % 60, 'h', 'min']
      : [Math.floor(minutes / 1440), Math.floor(minutes % 1440 / 60), 'd', 'h'];
    return `${big} ${bigUnit}` + (small ? ` ${small} ${smallUnit}` : '');
  }
}
