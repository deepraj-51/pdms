import { useState } from 'react'
import { Search } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/field'
import { Results, useDirectoryQuery } from '@/components/shared/directory'
import { Pagination } from '@/components/shared/Pagination'
import { companies, type CompanyChoice } from '@/features/companies/data'
import { pendingAccounts, type PendingAccount } from './data'

function usePicker() {
  const [term, setTerm] = useState('')
  const [page, setPage] = useState(0)
  return {
    params: { page, size: 5, ...(term ? { search: term } : {}) },
    setPage,
    search: (value: string) => { setTerm(value.trim()); setPage(0) },
  }
}

function SearchForm({ label, search }: { label: string; search: (term: string) => void }) {
  return <form className="flex gap-2" onSubmit={event => {
    event.preventDefault()
    search(String(new FormData(event.currentTarget).get('term')))
  }}>
    <Input name="term" type="search" maxLength={label.includes('company') ? 180 : 255} placeholder={label} aria-label={label} />
    <Button type="submit" aria-label="Search choices" variant="outline"><Search size={17} /></Button>
  </form>
}

export function CompanyPicker({ choose }: { choose: (company: CompanyChoice) => void }) {
  const picker = usePicker()
  const query = useDirectoryQuery('/companies', companies, { ...picker.params, sortBy: 'name' })
  return <div className="grid gap-3">
    <SearchForm label="Search company name" search={picker.search} />
    <Results query={query}>{data => <>
      {!data.content.length && <p className="text-sm">No matching companies. Add a company first or try another name.</p>}
      {data.content.map(company => <Button key={company.id} variant="outline"
        className="justify-start break-all text-left" onClick={() => choose(company)}>{company.name}</Button>)}
      {data.totalElements > data.size && <Pagination {...data} onPageChange={picker.setPage} />}
    </>}</Results>
  </div>
}

export function RecruiterAccountPicker({ choose }: { choose: (account: PendingAccount) => void }) {
  const picker = usePicker()
  const query = useDirectoryQuery('/users', pendingAccounts, {
    ...picker.params, role: 'COMPANY_RECRUITER', profileConfigured: false, active: true, sortBy: 'email',
  })
  return <div className="grid gap-3">
    <p className="text-sm text-muted-foreground">Choose an active recruiter account without a profile. Check the email before linking.</p>
    <SearchForm label="Search account email" search={picker.search} />
    <Results query={query}>{data => <>
      {!data.content.length && <p className="text-sm">No matching unlinked accounts.</p>}
      {data.content.map(account => <Button key={account.id} variant="outline"
        className="justify-start break-all text-left" onClick={() => choose(account)}>{account.email}</Button>)}
      {data.totalElements > data.size && <Pagination {...data} onPageChange={picker.setPage} />}
    </>}</Results>
  </div>
}
