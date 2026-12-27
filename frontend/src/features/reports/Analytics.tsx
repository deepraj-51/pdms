import { useState } from 'react'
import { Results, useDirectoryQuery } from '@/components/shared/directory'
import { Select } from '@/components/ui/field'
import { amount } from '@/features/dashboard/data'
import { monthly, packages, pipeline, root, trends } from './data'
import { Bars, ctc, definition, Grid, Metrics, type Props, rate, ReportCard } from './Shared'

export function Trends({ scope }: Props) {
  const query = useDirectoryQuery(root + 'trends', trends, scope)
  return <Results query={query}>{data => <ReportCard title="Placement rate by batch" scope={scope} note={definition}>
    <Bars percent values={data.map(t => [String(t.batchYear), t.placementPercentage])} />
    <Grid title="Batch statistics" columns={['Batch', 'Students', 'Placed', 'Unplaced', 'Placement rate', 'Average CTC']}
      rows={data.map(t => [t.batchYear, t.students, t.placed, t.unplaced, rate(t.placementPercentage), ctc(t.averageCtcLpa)])} />
  </ReportCard>}</Results>
}

const measures = { applications: 'Applications', drivesPublished: 'Published drives', offersIssued: 'Offers issued',
  accepted: 'Accepted', declined: 'Declined' }

export function Monthly({ scope }: Props) {
  const [key, setKey] = useState<keyof typeof measures>('applications')
  const query = useDirectoryQuery(root + 'monthly', monthly, scope)
  return <Results query={query}>{data => <ReportCard title="Monthly activity" scope={scope}
    note="Months use Indian Standard Time. Applications include resubmissions. Only months with activity appear.">
    <div className="mx-5 mb-4 max-w-60"><Select aria-label="Monthly metric" value={key}
      onChange={event => setKey(event.target.value as keyof typeof measures)}>
      {Object.entries(measures).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
    </Select></div>
    <Bars values={data.map(m => [m.month, m[key]])} />
    <Grid title="Monthly totals" columns={['Month', ...Object.values(measures)]}
      rows={data.map(m => [m.month, m.applications, m.drivesPublished, m.offersIssued, m.accepted, m.declined])} />
  </ReportCard>}</Results>
}

export function Funnel({ scope }: Props) {
  const query = useDirectoryQuery(root + 'funnel', pipeline, scope)
  return <Results query={query}>{f => <ReportCard title="Recruitment funnel" scope={scope}
    note="Counts follow applications, including withdrawals. Shortlisted counts passes before the final round. A single-round drive can skip this stage.">
    <Bars values={[['Applications', f.applications], ['Participated', f.participated], ['Shortlisted', f.shortlisted],
      ['Selected', f.selected], ['Offers issued', f.offers], ['Accepted', f.accepted]]} />
    <Metrics fields={{ 'Application → selection': rate(f.applicationToSelection), 'Selection → offer': rate(f.selectionToOffer),
      'Offer → acceptance': rate(f.offerToAcceptance), 'Application → acceptance': rate(f.applicationToAcceptance) }} />
  </ReportCard>}</Results>
}

const ranges: Record<string, string> = {
  '[0,3)': 'Under 3', '[3,5)': '3 to <5', '[5,10)': '5 to <10', '[10,15)': '10 to <15', '[15,20)': '15 to <20', '[20,+inf)': '20 or more',
}
export function Compensation({ scope }: Props) {
  const query = useDirectoryQuery(root + 'packages', packages, scope)
  return <Results query={query}>{({ summary: s, distribution }) => <div className="grid gap-4">
    <ReportCard title="Accepted packages" scope={scope} note={definition}>
      <Metrics fields={{ Highest: ctc(s.highestCtcLpa), Average: ctc(s.averageCtcLpa), Median: ctc(s.medianCtcLpa), Lowest: ctc(s.lowestCtcLpa) }} />
      <h3 className="mb-3 px-5 font-semibold">Monthly stipends</h3>
      <Metrics fields={{ 'Accepted stipends': s.acceptedStipends, 'Average stipend': amount(s.averageMonthlyStipend),
        'Highest stipend': amount(s.highestMonthlyStipend) }} />
    </ReportCard>
    <ReportCard title="CTC distribution" note="Students per annual package range in lakhs of rupees." scope={scope} csv="packages">
      <Bars values={distribution.map(b => [ranges[b.rangeLpa] ?? b.rangeLpa, b.students])} />
    </ReportCard>
  </div>}</Results>
}
