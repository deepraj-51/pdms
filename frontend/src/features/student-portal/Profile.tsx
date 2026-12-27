import { Heading, Results, useDirectoryQuery } from '@/components/shared/directory'
import { Badge } from '@/components/ui/badge'
import { useSession } from '@/stores/session'
import { time } from '@/features/offers/data'
import { me, profile } from './data'
import { Facts, Panel } from './shared'

export default function Profile() {
  const query = useDirectoryQuery(me, profile)
  const email = useSession(state => state.session?.account.email)
  return <>
    <Heading title="My profile" description="Contact the placement office to correct your academic records.">{null}</Heading>
    <Results query={query}>{p => <div className="grid gap-4 lg:grid-cols-2">
      <Panel title={p.fullName}>
        <Badge tone={p.verified ? 'success' : 'warning'}>{p.verified ? 'Verified' : 'Verification pending'}</Badge>
        <Facts fields={{ Email: email, 'Roll number': p.rollNo, Branch: p.branchName + ' (' + p.branchCode + ')', Batch: p.batchYear }} />
      </Panel>
      <Panel title="Academic record">
        <Facts fields={{ CGPA: p.cgpa, Backlogs: p.backlogs, 'Verified on': p.verifiedAt ? time(p.verifiedAt) : '—' }} />
        {!p.verified && <p className="text-sm">Academic verification is required before you can apply.</p>}
      </Panel>
    </div>}</Results>
  </>
}
