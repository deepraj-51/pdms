import { Heading, Results, useDirectoryQuery } from '@/components/shared/directory'
import { recruiterSchema } from '@/features/recruiters/data'
import { time } from '@/features/offers/data'

export default function Company() {
  const query = useDirectoryQuery('/recruiters/me', recruiterSchema)
  return <>
    <Heading title="My company" description="Contact the placement office to update your recruiter profile.">{null}</Heading>
    <Results query={query}>{p => <section className="max-w-2xl rounded-xl border bg-card p-6">
      <h2 className="mb-4 break-words text-xl font-semibold">{p.companyName}</h2>
      <dl className="divide-y text-sm">
        {Object.entries({ Email: p.email, Designation: p.designation || '—', 'Recruiter ID': p.id,
          'Company ID': p.companyId, 'Profile created': time(p.createdAt) }).map(([label, value]) =>
          <div className="flex flex-wrap justify-between gap-2 py-3" key={label}>
            <dt className="text-muted-foreground">{label}</dt><dd className="break-all">{value}</dd>
          </div>)}
      </dl>
    </section>}</Results>
  </>
}
